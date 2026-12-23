package com.example.savepass.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.R
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.sync.RemoteBackupInfo
import com.example.savepass.data.sync.RemoteCheck
import com.example.savepass.data.sync.SyncError
import com.example.savepass.data.sync.SyncOutcome
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.ui.common.ClipboardHelper
import com.example.savepass.domain.model.SortOrder
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.usecase.CheckRemoteUseCase
import com.example.savepass.domain.usecase.MergeWithCloudUseCase
import com.example.savepass.domain.usecase.RestoreFromCloudUseCase
import com.example.savepass.domain.usecase.SyncNowUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val entries: List<VaultEntry> = emptyList(),
    val query: String = "",
    val sortOrder: SortOrder = SortOrder.BY_TITLE,
    val selectedCategory: EntryCategory? = null,
    val connected: Boolean = false,
    val lastSyncAt: Long = 0L,
    val autoSync: Boolean = true,
    val needsAuth: Boolean = false,
)

/**
 * Vault tab: prefix (first-letter) search, category chips, sorting, and the
 * startup conflict dialog for Drive sync.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeEntries: com.example.savepass.domain.usecase.ObserveEntriesUseCase,
    private val syncNowUseCase: SyncNowUseCase,
    private val checkRemoteUseCase: CheckRemoteUseCase,
    private val restoreFromCloudUseCase: RestoreFromCloudUseCase,
    private val mergeWithCloudUseCase: MergeWithCloudUseCase,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val sortOrder = MutableStateFlow(SortOrder.BY_TITLE)
    private val selectedCategory = MutableStateFlow<EntryCategory?>(null)
    private val syncing = MutableStateFlow(false)
    private val syncError = MutableStateFlow<SyncError?>(null)
    private val conflict = MutableStateFlow<RemoteBackupInfo?>(null)
    private val messageRes = MutableStateFlow<Int?>(null)

    private var clipboardJob: Job? = null

    val uiState: StateFlow<HomeUiState> = combine(
        observeEntries(),
        query,
        sortOrder,
        selectedCategory,
        settingsRepository.settings,
    ) { entries, q, sort, category, settings ->
        HomeUiState(
            entries = filterAndSort(entries, q, sort, category),
            query = q,
            sortOrder = sort,
            selectedCategory = category,
            connected = settings.googleAccountEmail != null,
            lastSyncAt = settings.lastSyncAt,
            autoSync = settings.autoSyncEnabled,
            needsAuth = settings.syncNeedsAuth,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    val conflictState: StateFlow<RemoteBackupInfo?> = conflict.asStateFlow()
    val syncingState: StateFlow<Boolean> = syncing.asStateFlow()
    val syncErrorState: StateFlow<SyncError?> = syncError.asStateFlow()
    val messageResState: StateFlow<Int?> = messageRes.asStateFlow()

    init {
        // App-start check: is there a newer version on Drive?
        viewModelScope.launch {
            when (val result = checkRemoteUseCase()) {
                is RemoteCheck.NewerRemote -> conflict.value = result.backup
                else -> Unit
            }
        }
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun setSortOrder(order: SortOrder) {
        sortOrder.value = order
    }

    fun selectCategory(category: EntryCategory?) {
        selectedCategory.value = category
    }

    /** Quick copy from the list row: password first, login as fallback. */
    fun copyToClipboard(context: Context, entry: VaultEntry) {
        val text = entry.password ?: entry.login ?: return
        val copiedRes = if (entry.password != null) {
            R.string.clipboard_copied_password
        } else {
            R.string.clipboard_copied_login
        }
        viewModelScope.launch {
            val timeout = settingsRepository.settings.first().clipboardTimeoutSeconds
            clipboardJob?.cancel()
            clipboardJob = ClipboardHelper.copySensitive(
                context = context,
                label = "savepass",
                text = text,
                timeoutSeconds = timeout,
                scope = viewModelScope,
                onCopied = { messageRes.value = copiedRes },
                onCleared = { messageRes.value = R.string.clipboard_cleared },
            )
        }
    }

    fun syncNow() = runSyncAction { syncNowUseCase() }

    fun dismissConflict() {
        conflict.value = null
    }

    fun downloadFromCloud() {
        conflict.value = null
        runSyncAction { restoreFromCloudUseCase() }
    }

    fun keepLocal() {
        conflict.value = null
        runSyncAction { syncNowUseCase() }
    }

    fun mergeWithCloud() {
        conflict.value = null
        runSyncAction { mergeWithCloudUseCase() }
    }

    fun dismissError() {
        syncError.value = null
    }

    fun dismissMessage() {
        messageRes.value = null
    }

    private fun runSyncAction(action: suspend () -> SyncOutcome) {
        viewModelScope.launch {
            syncing.value = true
            syncError.value = null
            when (val outcome = action()) {
                is SyncOutcome.Fatal -> syncError.value = outcome.error
                else -> Unit
            }
            syncing.value = false
        }
    }

    private fun filterAndSort(
        entries: List<VaultEntry>,
        query: String,
        sort: SortOrder,
        category: EntryCategory?,
    ): List<VaultEntry> {
        val trimmed = query.trim()
        // Spec: «поиск по первой букве» — prefix match, case-insensitive.
        val comparator: Comparator<VaultEntry> = when (sort) {
            SortOrder.BY_TITLE -> compareBy { it.title.lowercase() }
            SortOrder.BY_UPDATED_AT -> compareByDescending { it.updatedAt }
        }
        return entries
            .filter { category == null || it.category == category }
            .filter { trimmed.isEmpty() || it.title.startsWith(trimmed, ignoreCase = true) }
            .sortedWith(comparator)
    }
}
