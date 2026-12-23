package com.example.savepass.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.savepass.R
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.sync.RemoteBackupInfo
import com.example.savepass.data.sync.SyncError
import com.example.savepass.domain.model.SortOrder
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.ui.common.EmptyState
import com.example.savepass.ui.common.LetterAvatar
import java.text.DateFormat
import java.util.Date

private sealed interface HomeItem {
    data class Header(val letter: Char) : HomeItem
    data class EntryRow(val entry: VaultEntry) : HomeItem
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenEntry: (String) -> Unit,
    onAddEntry: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val conflict by viewModel.conflictState.collectAsStateWithLifecycle()
    val syncing by viewModel.syncingState.collectAsStateWithLifecycle()
    val syncError by viewModel.syncErrorState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val syncErrorText = syncError?.let { error ->
        val mapped = stringResource(
            when (error) {
                SyncError.NETWORK -> R.string.error_network
                SyncError.AUTH_REQUIRED -> R.string.error_auth_required
                SyncError.WRONG_PASSWORD -> R.string.error_wrong_password
                SyncError.ENCRYPTION -> R.string.error_encryption
                SyncError.DRIVE -> R.string.error_drive
            },
        )
        stringResource(R.string.sync_status_error, mapped)
    }
    syncErrorText?.let { text ->
        LaunchedEffect(text) {
            snackbarHostState.showSnackbar(text)
            viewModel.dismissError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = viewModel::syncNow) {
                        if (syncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.cd_sync),
                            )
                        }
                    }
                    var sortMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.SortByAlpha,
                                contentDescription = stringResource(R.string.cd_sort),
                            )
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_sort_by_title)) },
                                onClick = {
                                    viewModel.setSortOrder(SortOrder.BY_TITLE)
                                    sortMenuOpen = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_sort_by_date)) },
                                onClick = {
                                    viewModel.setSortOrder(SortOrder.BY_UPDATED_AT)
                                    sortMenuOpen = false
                                },
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddEntry) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.home_add_entry),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            SyncStatusBanner(state = state)
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (state.entries.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.home_empty_title),
                    text = stringResource(R.string.home_empty_text),
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    homeItems(state).forEach { item ->
                        when (item) {
                            is HomeItem.Header -> {
                                item(key = "header_${item.letter}") {
                                    Text(
                                        text = item.letter.toString(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                                    )
                                    HorizontalDivider()
                                }
                            }

                            is HomeItem.EntryRow -> item(
                                key = item.entry.id,
                                contentType = "entry",
                            ) {
                                EntryRow(entry = item.entry, onClick = { onOpenEntry(item.entry.id) })
                            }
                        }
                    }
                }
            }
        }
    }

    conflict?.let { info ->
        ConflictDialog(
            info = info,
            onDownload = viewModel::downloadFromCloud,
            onKeepLocal = viewModel::keepLocal,
            onMerge = viewModel::mergeWithCloud,
            onDismiss = viewModel::dismissConflict,
        )
    }
}

@Composable
private fun SyncStatusBanner(state: HomeUiState) {
    val (icon, text) = when {
        !state.connected -> Icons.Default.CloudOff to stringResource(R.string.sync_status_not_connected)
        state.needsAuth -> Icons.Default.CloudOff to stringResource(R.string.sync_status_auth_required)
        !state.autoSync -> Icons.Default.CloudOff to stringResource(R.string.sync_status_off)
        state.lastSyncAt > 0 -> Icons.Default.CloudDone to stringResource(
            R.string.sync_status_synced_at,
            formatTimestamp(state.lastSyncAt),
        )
        else -> Icons.Default.CloudOff to stringResource(R.string.sync_status_never)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryRow(entry: VaultEntry, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(entry.title) },
        supportingContent = { Text(entry.login ?: "") },
        leadingContent = { LetterAvatar(title = entry.title, size = 44.dp) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun ConflictDialog(
    info: RemoteBackupInfo,
    onDownload: () -> Unit,
    onKeepLocal: () -> Unit,
    onMerge: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.conflict_title)) },
        text = {
            Column {
                Text(stringResource(R.string.conflict_message, formatTimestamp(info.exportedAt)))
                if (!info.canMerge) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.conflict_merge_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) { Text(stringResource(R.string.conflict_download)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onMerge, enabled = info.canMerge) {
                    Text(stringResource(R.string.conflict_merge))
                }
                TextButton(onClick = onKeepLocal) {
                    Text(stringResource(R.string.conflict_keep_local))
                }
            }
        },
    )
}

/** Groups entries under first-letter headers when sorted by title without a query. */
private fun homeItems(state: HomeUiState): List<HomeItem> = buildList {
    if (state.sortOrder == SortOrder.BY_TITLE && state.query.isBlank()) {
        var lastLetter: Char? = null
        state.entries.forEach { entry ->
            val letter = entry.title.trim().firstOrNull()?.uppercaseChar() ?: '#'
            if (letter != lastLetter) {
                add(HomeItem.Header(letter))
                lastLetter = letter
            }
            add(HomeItem.EntryRow(entry))
        }
    } else {
        state.entries.forEach { add(HomeItem.EntryRow(it)) }
    }
}

@Composable
fun formatTimestamp(timestamp: Long): String =
    remember(timestamp) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))
    }
