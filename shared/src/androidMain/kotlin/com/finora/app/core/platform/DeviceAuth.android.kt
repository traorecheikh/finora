package com.finora.app.core.platform

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

@Composable
actual fun rememberDeviceAuthenticator(
    title: String,
    unavailableMessage: String,
    onAuthenticated: () -> Unit,
    onError: (String?) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    // BIOMETRIC_STRONG | DEVICE_CREDENTIAL is not a supported combination below API 30
    // (canAuthenticate returns BIOMETRIC_ERROR_UNSUPPORTED on API 28-29), which would lock
    // PIN users out for good. Below API 30 use BIOMETRIC_WEAK | DEVICE_CREDENTIAL instead.
    val allowedAuthenticators = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
    val latestOnAuthenticated = rememberUpdatedState(onAuthenticated)
    val latestOnError = rememberUpdatedState(onError)
    // Fallback when BiometricPrompt can't be used: the system's own PIN/pattern/password screen.
    // Fails closed: only a successful device-credential check unlocks.
    val credentialLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            latestOnAuthenticated.value()
        } else {
            latestOnError.value("Déverrouillage annulé")
        }
    }

    return auth@{
        val hostActivity = activity
        if (hostActivity == null) {
            latestOnError.value(unavailableMessage)
            return@auth
        }
        if (BiometricManager.from(context).canAuthenticate(allowedAuthenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // BiometricPrompt unusable (unsupported combination, hardware error, …): ask for the
            // device PIN/pattern/password instead. Devices with no secure lock never reach this
            // overlay (RootViewModel unlocks them), so nobody is locked out and nothing fails open.
            val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val intent = keyguard?.createConfirmDeviceCredentialIntent(title, null)
            if (intent != null) {
                credentialLauncher.launch(intent)
            } else {
                latestOnError.value(unavailableMessage)
            }
            return@auth
        }
        val biometricPrompt = BiometricPrompt(
            hostActivity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    latestOnAuthenticated.value()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    latestOnError.value(if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) null else errString.toString())
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()
        biometricPrompt.authenticate(promptInfo)
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
