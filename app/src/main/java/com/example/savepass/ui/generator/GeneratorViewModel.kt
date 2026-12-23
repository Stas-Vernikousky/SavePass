package com.example.savepass.ui.generator

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.domain.security.GeneratorOptions
import com.example.savepass.domain.usecase.GeneratePasswordUseCase
import com.example.savepass.ui.common.ClipboardHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class GeneratorUiState(
    val options: GeneratorOptions = GeneratorOptions(),
    val password: String = "",
)

/** Standalone generator tab. Every change immediately produces a new password. */
@HiltViewModel
class GeneratorViewModel @Inject constructor(
    private val generatePasswordUseCase: GeneratePasswordUseCase,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(
        GeneratorUiState(password = generatePasswordUseCase(GeneratorOptions())),
    )
    val ui: StateFlow<GeneratorUiState> = _ui.asStateFlow()

    private val _messageRes = MutableStateFlow<Int?>(null)
    val messageRes: StateFlow<Int?> = _messageRes.asStateFlow()

    private var clipboardJob: Job? = null

    fun onOptionsChange(options: GeneratorOptions) {
        _ui.value = GeneratorUiState(options = options, password = generatePasswordUseCase(options))
    }

    fun regenerate() {
        _ui.value = _ui.value.copy(password = generatePasswordUseCase(_ui.value.options))
    }

    /** Copies the generated password with the 60-second clipboard wipe. */
    fun copyToClipboard(context: Context) {
        viewModelScope.launch {
            val timeout = settingsRepository.settings.first().clipboardTimeoutSeconds
            clipboardJob?.cancel()
            clipboardJob = ClipboardHelper.copySensitive(
                context = context,
                label = "savepass",
                text = _ui.value.password,
                timeoutSeconds = timeout,
                scope = viewModelScope,
                onCopied = { _messageRes.value = R.string.clipboard_copied_password },
                onCleared = { _messageRes.value = R.string.clipboard_cleared },
            )
        }
    }

    fun dismissMessage() {
        _messageRes.value = null
    }
}
