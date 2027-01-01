package de.dbauer.expensetracker.security

import android.content.Context
import android.os.Build
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.AuthenticationResult
import androidx.biometric.AuthenticationResultCallback
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.biometric_prompt_manager_title

/** Strong biometrics, and from Android 11 also the PIN, pattern or password of the device. */
val allowedAuthenticators =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    } else {
        BIOMETRIC_STRONG
    }

sealed interface BiometricResult {
    data class AuthenticationError(val error: String) : BiometricResult

    data object HardwareUnavailable : BiometricResult

    data object FeatureUnavailable : BiometricResult

    data object AuthenticationFailed : BiometricResult

    data object AuthenticationSuccess : BiometricResult

    data object AuthenticationNotSet : BiometricResult
}

fun canUseBiometric(context: Context): Boolean =
    when (BiometricManager.from(context).canAuthenticate(allowedAuthenticators)) {
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE,
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
        BiometricManager.BIOMETRIC_SUCCESS,
        -> true

        else -> false
    }

/** Returns a function that asks the user to authenticate. [onResult] is called on the main thread. */
@Composable
fun rememberBiometricPrompt(onResult: (BiometricResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val title = stringResource(Res.string.biometric_prompt_manager_title)
    val launcher =
        rememberAuthenticationLauncher(
            object : AuthenticationResultCallback {
                override fun onAuthResult(result: AuthenticationResult) {
                    when (result) {
                        is AuthenticationResult.Success -> {
                            onResult(BiometricResult.AuthenticationSuccess)
                        }

                        is AuthenticationResult.Error -> {
                            onResult(BiometricResult.AuthenticationError(result.errString.toString()))
                        }

                        // Not offered in the request
                        is AuthenticationResult.CustomFallbackSelected -> {}
                    }
                }

                override fun onAuthAttemptFailed() {
                    onResult(BiometricResult.AuthenticationFailed)
                }
            },
        )

    return {
        when (BiometricManager.from(context).canAuthenticate(allowedAuthenticators)) {
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> onResult(BiometricResult.HardwareUnavailable)
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> onResult(BiometricResult.FeatureUnavailable)
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> onResult(BiometricResult.AuthenticationNotSet)
            else -> launcher.launch(authenticationRequest(title))
        }
    }
}

private fun authenticationRequest(title: String): AuthenticationRequest {
    // Without a fallback, the prompt shows a cancel button.
    val fallbacks =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            arrayOf<Biometric.Fallback>(Biometric.Fallback.DeviceCredential)
        } else {
            emptyArray()
        }
    return Biometric
        .Builder(title, *fallbacks)
        .setMinStrength(Biometric.Strength.Class3())
        .build()
}
