package com.example.savepass.ui.common

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Biometric helpers shared by the unlock screen and the autofill auth activity.
 *
 * Allowed authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL, so the system
 * automatically offers the PIN/pattern/password fallback when biometrics are
 * unavailable or fail (spec: «fallback на PIN-код»).
 */
fun FragmentActivity.canUseBiometricUnlock(): Boolean {
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    return BiometricManager.from(this).canAuthenticate(authenticators) ==
        BiometricManager.BIOMETRIC_SUCCESS
}

fun FragmentActivity.showBiometricUnlock(
    title: String,
    subtitle: String,
    onSuccess: () -> Unit,
    onError: (CharSequence) -> Unit,
) {
    val prompt = BiometricPrompt(
        this,
        ContextCompat.getMainExecutor(this),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onError(errString)
            }
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        // No negative button: DEVICE_CREDENTIAL provides its own fallback UI.
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        .build()
    prompt.authenticate(info)
}
