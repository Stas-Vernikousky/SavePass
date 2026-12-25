package com.example.savepass.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.data.icon.IconSource
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.security.GeneratorOptions
import com.example.savepass.domain.usecase.GeneratePasswordUseCase
import com.example.savepass.domain.usecase.GetEntryUseCase
import com.example.savepass.domain.usecase.SaveEntryUseCase
import com.example.savepass.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditUiState(
    val entryId: String? = null,
    val title: String = "",
    val login: String = "",
    val password: String = "",
    val url: String = "",
    val notes: String = "",
    val category: EntryCategory = EntryCategory.OTHER,
    val tagsInput: String = "",
    val isNew: Boolean = true,
    val showGenerator: Boolean = false,
    val generatorOptions: GeneratorOptions = GeneratorOptions(),
    val generatedPassword: String = "",
    val titleError: Boolean = false,
    val createdAt: Long = 0L,
    val iconPath: String? = null,
    val iconFetching: Boolean = false,
    val iconMissing: Boolean = false,
)

/**
 * Editor with the built-in generator. For brand-new records a strong password
 * is auto-suggested right away (spec: «авто-предложение сильного пароля»).
 */
@HiltViewModel
class EntryEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getEntryUseCase: GetEntryUseCase,
    private val saveEntryUseCase: SaveEntryUseCase,
    private val generatePasswordUseCase: GeneratePasswordUseCase,
    private val iconFetcher: IconSource,
) : ViewModel() {

    private val routeEntryId: String? = savedStateHandle[Routes.EDIT_ARG_ID]

    private val _ui = MutableStateFlow(EditUiState())
    val ui: StateFlow<EditUiState> = _ui.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    init {
        if (routeEntryId != null) {
            viewModelScope.launch {
                getEntryUseCase(routeEntryId)?.let { entry ->
                    _ui.value = EditUiState(
                        entryId = entry.id,
                        title = entry.title,
                        login = entry.login.orEmpty(),
                        password = entry.password.orEmpty(),
                        url = entry.url.orEmpty(),
                        notes = entry.notes.orEmpty(),
                        category = entry.category,
                        tagsInput = entry.tags.joinToString(", "),
                        isNew = false,
                        createdAt = entry.createdAt,
                        iconPath = entry.iconPath,
                    )
                }
            }
        } else {
            // The password field starts EMPTY. A strong candidate is still
            // prepared for the generator panel — «Использовать этот пароль»
            // applies it explicitly when the user wants it.
            _ui.update { it.copy(generatedPassword = generatePasswordUseCase(GeneratorOptions())) }
        }
    }

    fun onTitleChange(value: String) = _ui.update { it.copy(title = value, titleError = false) }
    fun onLoginChange(value: String) = _ui.update { it.copy(login = value) }
    fun onPasswordChange(value: String) = _ui.update { it.copy(password = value) }
    fun onUrlChange(value: String) = _ui.update { it.copy(url = value) }
    fun onNotesChange(value: String) = _ui.update { it.copy(notes = value) }
    fun onCategoryChange(value: EntryCategory) = _ui.update { it.copy(category = value) }
    fun onTagsChange(value: String) = _ui.update { it.copy(tagsInput = value) }

    /** Manual "find icon by service name" — with the Google s2 fallback. */
    fun fetchIcon() {
        if (_ui.value.iconFetching) return
        viewModelScope.launch {
            _ui.update { it.copy(iconFetching = true, iconMissing = false) }
            val id = _ui.value.entryId ?: UUID.randomUUID().toString().also { newId ->
                // A stable id up-front: the icon file name and the saved
                // record id stay the same even before the first save.
                _ui.update { it.copy(entryId = newId) }
            }
            val state = _ui.value
            val file = iconFetcher.fetchAndStore(
                entryId = id,
                title = state.title,
                url = state.url.trim().ifEmpty { null },
                allowFallback = true,
            )
            _ui.update {
                if (file != null) {
                    it.copy(iconFetching = false, iconPath = file.absolutePath, iconMissing = false)
                } else {
                    it.copy(iconFetching = false, iconMissing = true)
                }
            }
        }
    }

    fun clearIcon() = _ui.update { it.copy(iconPath = null, iconMissing = false) }

    fun toggleGenerator() = _ui.update {
        it.copy(
            showGenerator = !it.showGenerator,
            generatedPassword = it.generatedPassword.ifEmpty { generatePasswordUseCase(it.generatorOptions) },
        )
    }

    fun onGeneratorOptionsChange(options: GeneratorOptions) = _ui.update {
        it.copy(generatorOptions = options, generatedPassword = generatePasswordUseCase(options))
    }

    fun regenerate() = _ui.update {
        it.copy(generatedPassword = generatePasswordUseCase(it.generatorOptions))
    }

    fun useGeneratedPassword() = _ui.update {
        it.copy(password = it.generatedPassword, showGenerator = false)
    }

    fun save() {
        val state = _ui.value
        if (state.title.isBlank()) {
            _ui.update { it.copy(titleError = true) }
            return
        }
        viewModelScope.launch {
            val entry = VaultEntry(
                id = state.entryId ?: UUID.randomUUID().toString(),
                title = state.title.trim(),
                login = state.login.trim().ifEmpty { null },
                password = state.password.ifEmpty { null },
                url = state.url.trim().ifEmpty { null },
                notes = state.notes.ifBlank { null },
                category = state.category,
                tags = state.tagsInput.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                iconPath = state.iconPath,
                createdAt = state.createdAt,
            )
            saveEntryUseCase(entry).onSuccess { _saved.value = true }
        }
    }
}
