package com.example.savepass.ui.detail

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.usecase.DeleteEntryUseCase
import com.example.savepass.domain.usecase.GetEntryUseCase
import com.example.savepass.ui.common.ClipboardHelper
import com.example.savepass.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Which field is being copied — drives the snackbar text. */
enum class CopyKind(@StringRes val copiedRes: Int) {
    LOGIN(R.string.clipboard_copied_login),
    PASSWORD(R.string.clipboard_copied_password),
    URL(R.string.clipboard_copied_url),
}

/**
 * Detail screen state. Password visibility is OFF by default (spec: «скрытие
 * по умолчанию»); copying schedules a 60-second clipboard wipe.
 */
@HiltViewModel
class EntryDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getEntryUseCase: GetEntryUseCase,
    private val deleteEntryUseCase: DeleteEntryUseCase,
    private val settingsRepository: com.example.savepass.data.settings.SettingsRepository,
) : ViewModel() {

    private val entryId: String = checkNotNull(savedStateHandle[Routes.DETAIL_ARG_ID])

    private val _entry = MutableStateFlow<VaultEntry?>(null)
    val entry: StateFlow<VaultEntry?> = _entry.asStateFlow()

    private val _passwordVisible = MutableStateFlow(false)
    val passwordVisible: StateFlow<Boolean> = _passwordVisible.asStateFlow()

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    private val _messageRes = MutableStateFlow<Int?>(null)
    val messageRes: StateFlow<Int?> = _messageRes.asStateFlow()

    private var clearClipboardJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _entry.value = getEntryUseCase(entryId)
        }
    }

    fun togglePasswordVisible() {
        _passwordVisible.value = !_passwordVisible.value
    }

    fun copyField(context: Context, kind: CopyKind) {
        val entry = _entry.value ?: return
        val text = when (kind) {
            CopyKind.LOGIN -> entry.login
            CopyKind.PASSWORD -> entry.password
            CopyKind.URL -> entry.url
        } ?: return
        viewModelScope.launch {
            val timeout = settingsRepository.settings.first().clipboardTimeoutSeconds
            // Restart the countdown when a new value is copied.
            clearClipboardJob?.cancel()
            clearClipboardJob = ClipboardHelper.copySensitive(
                context = context,
                label = "savepass",
                text = text,
                timeoutSeconds = timeout,
                scope = viewModelScope,
                onCopied = { _messageRes.value = kind.copiedRes },
                onCleared = { _messageRes.value = R.string.clipboard_cleared },
            )
        }
    }

    fun delete() {
        viewModelScope.launch {
            deleteEntryUseCase(entryId)
            _deleted.value = true
        }
    }

    fun dismissMessage() {
        _messageRes.value = null
    }
}
