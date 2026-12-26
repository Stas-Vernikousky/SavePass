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
import com.example.savepass.data.update.ApkInstaller
import com.example.savepass.domain.model.AppUpdate
import com.example.savepass.domain.repository.AppUpdateRepository
import com.example.savepass.domain.usecase.CheckForUpdatesUseCase
import com.example.savepass.domain.usecase.DownloadUpdateUseCase
import com.example.savepass.domain.usecase.SyncNowUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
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

/** Lifecycle of the in-app update flow. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Int) : UpdateState
    data class Ready(val update: AppUpdate, val file: File) : UpdateState
    data class Error(val messageRes: Int) : UpdateState
}

/** Security tab: sync, protection notes and the in-app updater. */
@HiltViewModel
class SecurityViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val syncNowUseCase: SyncNowUseCase,
    private val googleAuthManager: GoogleAuthManager,
    private val vaultCrypto: VaultCrypto,
    private val checkForUpdatesUseCase: CheckForUpdatesUseCase,
    private val downloadUpdateUseCase: DownloadUpdateUseCase,
    private val installer: ApkInstaller,
    updateRepository: AppUpdateRepository,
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

    val currentVersion: String = updateRepository.installedVersion()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _messageRes = MutableStateFlow<Int?>(null)
    val messageRes: StateFlow<Int?> = _messageRes.asStateFlow()

    private val _errorRes = MutableStateFlow<Int?>(null)
    val errorRes: StateFlow<Int?> = _errorRes.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    init {
        // Auto-check once when the tab opens.
        checkForUpdates()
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

    // ---- In-app updates ----

    fun checkForUpdates() {
        if (_updateState.value is UpdateState.Checking || _updateState.value is UpdateState.Downloading) return
        viewModelScope.launch {
            _updateState.value = UpdateState.Checking
            checkForUpdatesUseCase().fold(
                onSuccess = { update ->
                    _updateState.value =
                        if (update != null) UpdateState.Available(update) else UpdateState.UpToDate
                },
                onFailure = { _updateState.value = UpdateState.Error(R.string.update_check_failed) },
            )
        }
    }

    /** Downloads the APK, then hands it to the system installer. */
    fun downloadAndInstall(update: AppUpdate) {
        viewModelScope.launch {
            _updateState.value = UpdateState.Downloading(update, 0)
            downloadUpdateUseCase(update) { percent ->
                _updateState.value = UpdateState.Downloading(update, percent)
            }.fold(
                onSuccess = { file ->
                    _updateState.value = UpdateState.Ready(update, file)
                    if (installer.canInstall()) {
                        installer.install(file)
                    } else {
                        installer.openUnknownSourcesSettings()
                        _messageRes.value = R.string.update_install_permission
                    }
                },
                onFailure = { _updateState.value = UpdateState.Error(R.string.update_download_failed) },
            )
        }
    }

    /** Second tap: after the user granted the "install unknown apps" permission. */
    fun installDownloaded() {
        val state = _updateState.value
        if (state is UpdateState.Ready) {
            if (installer.canInstall()) {
                installer.install(state.file)
            } else {
                installer.openUnknownSourcesSettings()
            }
        }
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
