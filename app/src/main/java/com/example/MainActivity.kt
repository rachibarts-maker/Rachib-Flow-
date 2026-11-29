package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.media.VoiceoverEngine
import com.example.model.AgeStatus
import com.example.ui.screens.AgeVerificationScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.RachibFlowAppShell
import com.example.ui.theme.FlowCyan
import com.example.ui.theme.RachibFlowTheme
import com.example.ui.theme.StudioBackground
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before rendering UI or creating ViewModels
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            RachibFlowTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val isFirebaseInitialized = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty()
    }
    if (!isFirebaseInitialized) {
        MissingFirebaseConfigScreen()
        return
    }

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val context = LocalContext.current
        val appContext = context.applicationContext
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }
        val voiceoverEngine = remember(appContext) { VoiceoverEngine(appContext) }

        DisposableEffect(voiceoverEngine) {
            onDispose { voiceoverEngine.release() }
        }

        key(user.uid) {
            val viewModel: StudioViewModel = viewModel(
                key = user.uid,
                factory = StudioViewModel.provideFactory(
                    appContext = appContext,
                    currentUserId = user.uid,
                    currentUserDisplayName = user.displayName ?: user.email ?: "Creator",
                    currentUserEmail = user.email ?: "",
                    voiceoverEngine = voiceoverEngine
                )
            )
            AuthenticatedFlowGate(
                viewModel = viewModel,
                onSignOut = {
                    viewModel.stopPreview()
                    signOut(credentialManager, scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedFlowGate(
    viewModel: StudioViewModel,
    onSignOut: () -> Unit
) {
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val profileInitError by viewModel.profileInitError.collectAsStateWithLifecycle()
    val controls by viewModel.controls.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            if (!profileInitError.isNullOrBlank()) {
                ProfileLoadErrorScreen(
                    message = profileInitError!!,
                    onRetry = viewModel::retryProfileInitialization,
                    onSignOut = onSignOut
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioBackground),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = FlowCyan)
                }
            }
        }
        is UiState.Error -> {
            ProfileLoadErrorScreen(
                message = state.message,
                onRetry = viewModel::retryProfileInitialization,
                onSignOut = onSignOut
            )
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                if (!profileInitError.isNullOrBlank()) {
                    ProfileLoadErrorScreen(
                        message = profileInitError!!,
                        onRetry = viewModel::retryProfileInitialization,
                        onSignOut = onSignOut
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StudioBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FlowCyan)
                    }
                }
            } else if (profile.resolvedAgeStatus() != AgeStatus.VERIFIED_18_PLUS) {
                AgeVerificationScreen(
                    ageStatus = profile.resolvedAgeStatus(),
                    isSubmitting = controls.isVerifyingAge,
                    errorMessage = controls.errorMessage,
                    onSubmitBirthDate = viewModel::submitBirthDate,
                    onSignOut = onSignOut
                )
            } else {
                RachibFlowAppShell(
                    viewModel = viewModel,
                    userProfile = profile,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun MissingFirebaseConfigScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
            .systemBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Firebase Configuration Missing",
            style = MaterialTheme.typography.titleLarge,
            color = FlowCyan,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "This APK was built without app/google-services.json. Add GOOGLE_SERVICES_JSON to GitHub Repository Secrets and re-run the workflow, or build the APK directly from AI Studio.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ProfileLoadErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
            .systemBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Connection Error",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onRetry) {
            Text("Retry")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onSignOut) {
            Text("Sign out")
        }
    }
}
