package com.example.savepass.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.sync.RemoteBackupInfo
import com.example.savepass.data.sync.RemoteCheck
import com.example.savepass.data.sync.SyncError
import com.example.savepass.data.sync.SyncOutcome
import com.example.savepass.domain.model.SortOrder
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.usecase.CheckRemoteUseCase
import com.example.savepass.domain.usecase.MergeWithCloudUseCase
import com.example.savepass.domain.usecase.RestoreFromCloudUseCase
import com.example.savepass.domain.usecase.SyncNowUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val entries: List<VaultEntry> = emptyList(),
    val query: String = "",
    val sortOrder: SortOrder = SortOrder.BY_TITLE,
    val connected: Boolean = false,
    val lastSyncAt: Long = 0L,
    val autoSync: Boolean = true,
    val needsAuth: Boolean = false,
)

/**
 * Home list: search by the first letter of the service name, sorting by
 * title / change date, and the sync status banner + conflict dialog.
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
    private val syncing = MutableStateFlow(false)
    private val syncError = MutableStateFlow<SyncError?>(null)
    private val conflict = MutableStateFlow<RemoteBackupInfo?>(null)

    val uiState: StateFlow<HomeUiState> =
        combine(observeEntries(), query, sortOrder, settingsRepository.settings) { entries, q, sort, settings ->
            HomeUiState(
                entries = filterAndSort(entries, q, sort),
                query = q,
                sortOrder = sort,
                connected = settings.googleAccountEmail != null,
                lastSyncAt = settings.lastSyncAt,
                autoSync = settings.autoSyncEnabled,
                needsAuth = settings.syncNeedsAuth,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    val conflictState: StateFlow<RemoteBackupInfo?> = conflict.asStateFlow()
    val syncingState: StateFlow<Boolean> = syncing.asStateFlow()
    val syncErrorState: StateFlow<SyncError?> = syncError.asStateFlow()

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

    private fun filterAndSort(entries: List<VaultEntry>, query: String, sort: SortOrder): List<VaultEntry> {
        val trimmed = query.trim()
        // Spec: «поиск по первой букве» — prefix match, case-insensitive.
        val filtered = if (trimmed.isEmpty()) {
            entries
        } else {
            entries.filter { it.title.startsWith(trimmed, ignoreCase = true) }
        }
        return when (sort) {
            SortOrder.BY_TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.BY_UPDATED_AT -> filtered.sortedByDescending { it.updatedAt }
        }
    }
}
