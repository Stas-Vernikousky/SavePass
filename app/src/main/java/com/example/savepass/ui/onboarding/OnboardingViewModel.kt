package com.example.savepass.ui.onboarding

import android.app.Activity
import android.content.Intent
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.data.drive.GoogleAuthManager
import com.example.savepass.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Onboarding: explains why the single Drive permission is requested, optionally
 * connects Google Drive, and creates the vault (master password + keys).
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val vaultCrypto: VaultCrypto,
    private val googleAuthManager: GoogleAuthManager,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _confirm = MutableStateFlow("")
    val confirm: StateFlow<String> = _confirm.asStateFlow()

    private val _errorRes = MutableStateFlow<Int?>(null)
    val errorRes: StateFlow<Int?> = _errorRes.asStateFlow()

    private val _driveEmail = MutableStateFlow<String?>(null)
    val driveEmail: StateFlow<String?> = _driveEmail.asStateFlow()

    fun signInIntent(activity: Activity): Intent = googleAuthManager.signInIntent(activity)

    /** Called with the ActivityResult data after the Google sign-in flow. */
    fun onDriveResult(data: Intent?) {
        val email = googleAuthManager.handleSignInResult(data)
        if (email != null) {
            _driveEmail.value = email
            viewModelScope.launch { settingsRepository.setGoogleAccountEmail(email) }
        }
    }

    fun onPasswordChange(value: String) {
        _password.value = value
        _errorRes.value = null
    }

    fun onConfirmChange(value: String) {
        _confirm.value = value
        _errorRes.value = null
    }

    fun createVault() {
        viewModelScope.launch {
            val password = _password.value
            when {
                password.length < MIN_PASSWORD_LENGTH ->
                    _errorRes.value = R.string.onboarding_password_too_short

                password != _confirm.value ->
                    _errorRes.value = R.string.onboarding_password_mismatch

                else -> vaultCrypto.setup(password.toCharArray()).fold(
                    onSuccess = { _errorRes.value = null },
                    onFailure = { throwable ->
                        _errorRes.value = if (throwable is IllegalArgumentException) {
                            R.string.onboarding_password_too_short
                        } else {
                            R.string.error_generic
                        }
                    },
                )
            }
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}
