package com.example.savepass.ui.security

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.data.drive.GoogleAuthManager
import com.example.savepass.data.drive.SignInResult
import com.example.savepass.data.settings.SettingsRepository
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

data class SecurityUiState(
    val autoSyncEnabled: Boolean = true,
    val googleEmail: String? = null,
    val lastSyncAt: Long = 0L,
    val needsAuth: Boolean = false,
)

/** Security tab: sync, Drive connection, autofill setup and "lock now". */
@HiltViewModel
class SecurityViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val syncNowUseCase: SyncNowUseCase,
    private val googleAuthManager: GoogleAuthManager,
    private val vaultCrypto: VaultCrypto,
) : ViewModel() {

    val uiState: StateFlow<SecurityUiState> = settingsRepository.settings
        .map { settings ->
            SecurityUiState(
                autoSyncEnabled = settings.autoSyncEnabled,
                googleEmail = settings.googleAccountEmail,
                lastSyncAt = settings.lastSyncAt,
                needsAuth = settings.syncNeedsAuth,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SecurityUiState())

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _messageRes = MutableStateFlow<Int?>(null)
    val messageRes: StateFlow<Int?> = _messageRes.asStateFlow()

    private val _errorRes = MutableStateFlow<Int?>(null)
    val errorRes: StateFlow<Int?> = _errorRes.asStateFlow()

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
        when (val result = googleAuthManager.handleSignInResult(data)) {
            is SignInResult.Success -> viewModelScope.launch {
                settingsRepository.setGoogleAccountEmail(result.email)
                settingsRepository.setSyncNeedsAuth(false)
            }

            is SignInResult.Error ->
                _errorRes.value = googleAuthManager.errorMessageRes(result.statusCode)

            SignInResult.Cancelled -> Unit
        }
    }

    fun disconnectDrive() {
        googleAuthManager.signOut()
        viewModelScope.launch { settingsRepository.setGoogleAccountEmail(null) }
    }

    fun lockNow() {
        vaultCrypto.lock()
    }

    /** Opens the system screen/dialog to pick SavePass as the autofill provider. */
    fun openAutofillSettings(activity: Activity) {
        val direct = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
            .setData(Uri.parse("package:${activity.packageName}"))
        runCatching {
            activity.startActivity(direct)
        }.onFailure {
            runCatching { activity.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    fun dismissMessage() {
        _messageRes.value = null
    }

    fun dismissError() {
        _errorRes.value = null
    }
}

/** Maps sync errors to user-facing messages. */
fun SyncError.toMessageRes(): Int = when (this) {
    SyncError.NETWORK -> R.string.error_network
    SyncError.AUTH_REQUIRED -> R.string.error_auth_required
    SyncError.WRONG_PASSWORD -> R.string.error_wrong_password
    SyncError.ENCRYPTION -> R.string.error_encryption
    SyncError.DRIVE -> R.string.error_drive
}
