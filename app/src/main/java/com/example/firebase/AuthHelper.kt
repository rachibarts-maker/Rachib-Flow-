package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private const val TAG = "Auth"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val activityContext = context.findActivity() ?: context
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onAuthError("Google Sign-In configuration missing: add google-services.json or build directly from AI Studio.")
        return
    }

    val activityContext = context.findActivity()
    if (activityContext == null) {
        onAuthError("Unable to launch Google Sign-In from non-activity context.")
        return
    }

    scope.launch {
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val startedAtMs = SystemClock.elapsedRealtime()
        try {
            val cred = credentialManager.getCredential(activityContext, primaryRequest).credential
            completeFirebaseGoogleSignIn(cred, onAuthSuccess, onAuthError)
            return@launch
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
            Log.w(TAG, "Primary Sign-In cancelled after ${elapsedMs}ms: ${e.message}", e)
            if (elapsedMs >= 900L) {
                onAuthCancelled()
                return@launch
            }
            // Fast cancellation (<900ms) often indicates Play Services / SHA-1 mismatch or OEM CredentialManager quirk; try GoogleIdOption fallback.
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Primary GetSignInWithGoogleOption failed (${e::class.java.simpleName}): ${e.message}", e)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during primary Google Sign-In", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed.")
            return@launch
        }

        // Fallback to GetGoogleIdOption (works on devices where GetSignInWithGoogleOption fails)
        val fallbackOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()
        val fallbackRequest = GetCredentialRequest.Builder()
            .addCredentialOption(fallbackOption)
            .build()

        val fallbackStartedAtMs = SystemClock.elapsedRealtime()
        try {
            val cred = credentialManager.getCredential(activityContext, fallbackRequest).credential
            completeFirebaseGoogleSignIn(cred, onAuthSuccess, onAuthError)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = SystemClock.elapsedRealtime() - fallbackStartedAtMs
            Log.w(TAG, "Fallback Sign-In cancelled after ${elapsedMs}ms: ${e.message}", e)
            if (elapsedMs >= 900L) {
                onAuthCancelled()
            } else {
                val sha1 = getAppSigningSha1(activityContext)
                onAuthError(
                    "Google Sign-In was rejected by Play Services (possible SHA-1 signing mismatch on GitHub APK). " +
                        (sha1?.let { "App SHA-1: $it. Use DEBUG_KEYSTORE_BASE64 in GitHub Secrets or download the APK from AI Studio." }
                            ?: "Download the APK directly from AI Studio or check DEBUG_KEYSTORE_BASE64.")
                )
            }
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available", e)
            val sha1 = getAppSigningSha1(activityContext)
            onAuthError(
                "No Google account available for Sign-In on this device, or app signing SHA-1 is not registered in Firebase." +
                    (sha1?.let { " (SHA-1: $it)" } ?: "")
            )
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Fallback Google Sign-In failed (${e::class.java.simpleName})", e)
            val sha1 = getAppSigningSha1(activityContext)
            onAuthError(
                (e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed") +
                    (sha1?.let { "\nApp SHA-1: $it" } ?: "")
            )
        } catch (e: Exception) {
            Log.e(TAG, "Fallback Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

private suspend fun completeFirebaseGoogleSignIn(
    cred: androidx.credentials.Credential,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
    } else {
        onAuthError("Unexpected credential type returned.")
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return try {
        context.getString(resId).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

@Suppress("DEPRECATION")
private fun getAppSigningSha1(context: Context): String? = try {
    val pm = context.packageManager
    val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        info.signingInfo?.apkContentsSigners
    } else {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
    }
    val certBytes = certs?.firstOrNull()?.toByteArray() ?: return null
    val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
    digest.joinToString(":") { "%02X".format(it) }
} catch (_: Exception) {
    null
}
