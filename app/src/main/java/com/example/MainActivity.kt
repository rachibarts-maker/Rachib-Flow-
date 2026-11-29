package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.google.firebase.auth.auth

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
    val controls by viewModel.controls.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioBackground),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = FlowCyan)
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioBackground),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioBackground),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = FlowCyan)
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
