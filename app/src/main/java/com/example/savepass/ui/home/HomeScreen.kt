package com.example.savepass.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.savepass.R
import com.example.savepass.data.sync.RemoteBackupInfo
import com.example.savepass.data.sync.SyncError
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.domain.model.SortOrder
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.ui.common.EmptyState
import com.example.savepass.ui.common.LetterAvatar
import com.example.savepass.ui.common.VaultIcon
import com.example.savepass.ui.detail.categoryNameRes
import java.text.DateFormat
import java.util.Date

/**
 * Vault tab per the design concept: «Encrypted» pill, big title, rounded
 * search field with sort, category chips, card-style rows with a quick copy
 * button, green FAB — the bottom navigation is provided by the NavHost.
 */
@Composable
fun HomeScreen(
    onOpenEntry: (String) -> Unit,
    onAddEntry: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val conflict by viewModel.conflictState.collectAsStateWithLifecycle()
    val syncError by viewModel.syncErrorState.collectAsStateWithLifecycle()
    val messageRes by viewModel.messageResState.collectAsStateWithLifecycle()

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
    val messageText = messageRes?.let { stringResource(it) }
    messageText?.let { text ->
        LaunchedEffect(text) {
            snackbarHostState.showSnackbar(text)
            viewModel.dismissMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            VaultHeader(onOpenSettings = onOpenSettings)
            Spacer(modifier = Modifier.height(12.dp))
            SearchField(
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                sort = state.sortOrder,
                onSortSelect = viewModel::setSortOrder,
            )
            Spacer(modifier = Modifier.height(12.dp))
            CategoryChipRow(
                selected = state.selectedCategory,
                onSelect = viewModel::selectCategory,
            )
            if (!state.connected || state.needsAuth) {
                Text(
                    text = stringResource(
                        if (!state.connected) R.string.sync_status_not_connected else R.string.sync_status_auth_required,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 10.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            if (state.entries.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.home_empty_title),
                    text = stringResource(R.string.home_empty_text),
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = 120.dp,
                    ),
                ) {
                    items(state.entries, key = { it.id }) { entry ->
                        EntryCard(
                            entry = entry,
                            onOpen = { onOpenEntry(entry.id) },
                            onCopy = { viewModel.copyToClipboard(context, entry) },
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onAddEntry,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 24.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = androidx.compose.foundation.shape.CircleShape,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.home_add_entry),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
        )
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

/** «Encrypted» pill + big Vault title + settings button. */
@Composable
fun VaultHeader(onOpenSettings: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.vault_encrypted),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.vault_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                )
            }
        }
    }
}

/** Rounded search field with the sort menu on the trailing side. */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    sort: SortOrder,
    onSortSelect: (SortOrder) -> Unit,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.home_search_hint)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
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
                            onSortSelect(SortOrder.BY_TITLE)
                            sortMenuOpen = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_sort_by_date)) },
                        onClick = {
                            onSortSelect(SortOrder.BY_UPDATED_AT)
                            sortMenuOpen = false
                        },
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    )
}

/** Category chips: All + built-in categories, concept-style green selection. */
@Composable
fun CategoryChipRow(
    selected: EntryCategory?,
    onSelect: (EntryCategory?) -> Unit,
) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.filter_all)) },
                colors = chipColors(),
            )
        }
        items(EntryCategory.entries) { category ->
            FilterChip(
                selected = selected == category,
                onClick = { onSelect(category) },
                label = { Text(stringResource(categoryNameRes(category))) },
                colors = chipColors(),
            )
        }
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
)

/** Card-style list row with the quick password copy button. */
@Composable
fun EntryCard(
    entry: VaultEntry,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VaultIcon(title = entry.title, iconPath = entry.iconPath, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = entry.login.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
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

@Composable
fun formatTimestamp(timestamp: Long): String =
    remember(timestamp) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))
    }
