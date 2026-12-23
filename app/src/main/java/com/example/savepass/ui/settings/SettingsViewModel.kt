package com.example.savepass.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.data.drive.GoogleAuthManager
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.settings.ThemeMode
import com.example.savepass.data.sync.SyncError
import com.example.savepass.data.sync.SyncOutcome
import com.example.savepass.domain.usecase.SyncNowUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoSyncEnabled: Boolean = true,
    val googleEmail: String? = null,
    val lastSyncAt: Long = 0L,
    val needsAuth: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val syncNowUseCase: SyncNowUseCase,
    private val googleAuthManager: GoogleAuthManager,
    private val vaultCrypto: VaultCrypto,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settingsRepository.settings
        .map { settings ->
            SettingsUiState(
                themeMode = settings.themeMode,
                autoSyncEnabled = settings.autoSyncEnabled,
                googleEmail = settings.googleAccountEmail,
                lastSyncAt = settings.lastSyncAt,
                needsAuth = settings.syncNeedsAuth,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _messageRes = MutableStateFlow<Int?>(null)
    val messageRes: StateFlow<Int?> = _messageRes.asStateFlow()

    private val _errorRes = MutableStateFlow<Int?>(null)
    val errorRes: StateFlow<Int?> = _errorRes.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAutoSyncEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSyncEnabled(value) }
    }

    fun syncNow() {
        viewModelScope.launch {
            _syncing.value = true
            _errorRes.value = null
            when (val outcome = syncNowUseCase()) {
                is SyncOutcome.Fatal -> _errorRes.value = outcome.error.toMessageRes()
                else -> Unit
            }
            _syncing.value = false
        }
    }

    fun signInIntent(activity: Activity): Intent = googleAuthManager.signInIntent(activity)

    fun onDriveResult(data: Intent?) {
        val email = googleAuthManager.handleSignInResult(data)
        if (email != null) {
            viewModelScope.launch {
                settingsRepository.setGoogleAccountEmail(email)
                settingsRepository.setSyncNeedsAuth(false)
            }
        }
    }

    fun disconnectDrive() {
        googleAuthManager.signOut()
        viewModelScope.launch { settingsRepository.setGoogleAccountEmail(null) }
    }

    fun lockNow() {
        vaultCrypto.lock()
    }

    fun changeMasterPassword(newPassword: String) {
        viewModelScope.launch {
            vaultCrypto.changeMasterPassword(newPassword.toCharArray()).fold(
                onSuccess = { _messageRes.value = R.string.settings_change_password_done },
                onFailure = { _errorRes.value = R.string.onboarding_password_too_short },
            )
        }
    }

    fun dismissMessage() {
        _messageRes.value = null
    }

    fun dismissError() {
        _errorRes.value = null
    }
}

/** Maps sync errors to user-facing Russian/English messages. */
fun SyncError.toMessageRes(): Int = when (this) {
    SyncError.NETWORK -> R.string.error_network
    SyncError.AUTH_REQUIRED -> R.string.error_auth_required
    SyncError.WRONG_PASSWORD -> R.string.error_wrong_password
    SyncError.ENCRYPTION -> R.string.error_encryption
    SyncError.DRIVE -> R.string.error_drive
}
