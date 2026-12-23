package com.example.savepass.ui.detail

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.ui.common.LetterAvatar
import com.example.savepass.ui.home.formatTimestamp

/**
 * Record viewer. The password is hidden behind the "eye" toggle by default;
 * every copy button wipes the clipboard after the configured timeout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entryId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    viewModel: EntryDetailViewModel = hiltViewModel(),
) {
    val entry by viewModel.entry.collectAsStateWithLifecycle()
    val passwordVisible by viewModel.passwordVisible.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val messageRes by viewModel.messageRes.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val messageText = messageRes?.let { stringResource(it) }
    messageText?.let { text ->
        LaunchedEffect(text) {
            snackbarHostState.showSnackbar(text)
            viewModel.dismissMessage()
        }
    }
    LaunchedEffect(deleted) {
        if (deleted) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(entry?.title.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit))
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        entry?.let { current ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LetterAvatar(title = current.title, size = 64.dp)
                    Spacer(modifier = Modifier.size(16.dp))
                    Column {
                        Text(current.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = stringResource(R.string.detail_updated, formatTimestamp(current.updatedAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(categoryNameRes(current.category))) },
                    )
                    current.tags.takeIf { it.isNotEmpty() }?.let { tags ->
                        AssistChip(onClick = {}, label = { Text(tags.joinToString(" · ")) })
                    }
                }

                ListItem(
                    headlineContent = { Text(current.login ?: "—") },
                    overlineContent = { Text(stringResource(R.string.detail_login)) },
                    trailingContent = {
                        IconButton(
                            onClick = { viewModel.copyField(context, CopyKind.LOGIN) },
                            enabled = current.login != null,
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.detail_copy_login))
                        }
                    },
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = if (passwordVisible) current.password ?: "—" else "••••••••••••",
                        )
                    },
                    overlineContent = { Text(stringResource(R.string.detail_password)) },
                    trailingContent = {
                        Row {
                            IconButton(
                                onClick = viewModel::togglePasswordVisible,
                                enabled = current.password != null,
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = stringResource(
                                        if (passwordVisible) R.string.cd_hide_password else R.string.cd_show_password,
                                    ),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.copyField(context, CopyKind.PASSWORD) },
                                enabled = current.password != null,
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.detail_copy_password))
                            }
                        }
                    },
                )
                ListItem(
                    headlineContent = { Text(current.url ?: "—") },
                    overlineContent = { Text(stringResource(R.string.detail_url)) },
                    trailingContent = {
                        IconButton(
                            onClick = {
                                current.url?.let { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                                    }
                                }
                            },
                            enabled = current.url != null,
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = stringResource(R.string.cd_open_url))
                        }
                    },
                )
                if (!current.notes.isNullOrBlank()) {
                    ListItem(
                        headlineContent = { Text(current.notes ?: "") },
                        overlineContent = { Text(stringResource(R.string.detail_notes)) },
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.detail_delete_title)) },
            text = { Text(stringResource(R.string.detail_delete_message, entry?.title.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.detail_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

fun categoryNameRes(category: EntryCategory): Int = when (category) {
    EntryCategory.OTHER -> R.string.category_other
    EntryCategory.EMAIL -> R.string.category_email
    EntryCategory.SOCIAL -> R.string.category_social
    EntryCategory.FINANCE -> R.string.category_finance
    EntryCategory.WORK -> R.string.category_work
    EntryCategory.SHOPPING -> R.string.category_shopping
    EntryCategory.ENTERTAINMENT -> R.string.category_entertainment
    EntryCategory.DEVELOPMENT -> R.string.category_development
}
