package com.example.savepass.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.settings.ThemeMode
import com.example.savepass.data.update.ApkInstaller
import com.example.savepass.domain.model.AppUpdate
import com.example.savepass.domain.repository.AppUpdateRepository
import com.example.savepass.domain.usecase.CheckForUpdatesUseCase
import com.example.savepass.domain.usecase.DownloadUpdateUseCase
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

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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

/** Settings tab: appearance, master password and the in-app updater. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val vaultCrypto: VaultCrypto,
    private val checkForUpdatesUseCase: CheckForUpdatesUseCase,
    private val downloadUpdateUseCase: DownloadUpdateUseCase,
    private val installer: ApkInstaller,
    updateRepository: AppUpdateRepository,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settingsRepository.settings
        .map { settings -> SettingsUiState(themeMode = settings.themeMode) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    val currentVersion: String = updateRepository.installedVersion()

    private val _messageRes = MutableStateFlow<Int?>(null)
    val messageRes: StateFlow<Int?> = _messageRes.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    init {
        // Auto-check once when the tab opens.
        checkForUpdates()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun changeMasterPassword(newPassword: String) {
        viewModelScope.launch {
            vaultCrypto.changeMasterPassword(newPassword.toCharArray()).fold(
                onSuccess = { _messageRes.value = R.string.settings_change_password_done },
                onFailure = { _messageRes.value = R.string.onboarding_password_too_short },
            )
        }
    }

    fun dismissMessage() {
        _messageRes.value = null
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
