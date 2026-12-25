package com.example.savepass.ui.detail

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.savepass.R
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.ui.common.LetterAvatar
import com.example.savepass.ui.common.VaultIcon
import com.example.savepass.ui.common.PasswordStrengthIndicator

/**
 * Record viewer per the design concept: header card, sectioned cards
 * (username / password + strength / website / notes) and the bottom
 * Share + Move to Trash actions.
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
                title = { Text(stringResource(R.string.details_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.edit), color = MaterialTheme.colorScheme.primary)
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        entry?.let { current ->
            val openUrl: () -> Unit = {
                current.url?.let { url ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                    }
                }
            }
            val loginLabel = stringResource(R.string.detail_login)
            val passwordLabel = stringResource(R.string.detail_password)
            val websiteLabel = stringResource(R.string.detail_url)
            val notesLabel = stringResource(R.string.detail_notes)
            val share: () -> Unit = {
                val text = buildString {
                    append(current.title)
                    current.login?.let { append("\n" + loginLabel + ": " + it) }
                    current.password?.let { append("\n" + passwordLabel + ": " + it) }
                    current.url?.let { append("\n" + websiteLabel + ": " + it) }
                    current.notes?.takeIf { it.isNotBlank() }?.let {
                        append("\n" + notesLabel + ": " + it)
                    }
                }
                runCatching {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, null))
                }
            }

            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VaultIcon(title = current.title, iconPath = current.iconPath, size = 56.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(text = current.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = buildString {
                                    append(stringResource(categoryNameRes(current.category)))
                                    if (current.tags.isNotEmpty()) {
                                        append(" · ")
                                        append(current.tags.joinToString(" · "))
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Username
                SectionCard(label = stringResource(R.string.detail_login)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = current.login ?: "—",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { viewModel.copyField(context, CopyKind.LOGIN) },
                            enabled = current.login != null,
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.detail_copy_login))
                        }
                    }
                }

                // Password + strength
                SectionCard(label = stringResource(R.string.detail_password)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (passwordVisible) current.password ?: "—" else "••••••••••••",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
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
                    if (current.password != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        PasswordStrengthIndicator(password = current.password)
                    }
                }

                // Website
                SectionCard(label = stringResource(R.string.detail_url)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = current.url ?: "—",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (current.url != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (current.url != null) {
                                        Modifier.clickable(onClick = openUrl)
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        IconButton(onClick = openUrl, enabled = current.url != null) {
                            Icon(Icons.Default.OpenInNew, contentDescription = stringResource(R.string.cd_open_url))
                        }
                    }
                }

                // Notes
                if (!current.notes.isNullOrBlank()) {
                    SectionCard(label = stringResource(R.string.detail_notes)) {
                        Text(text = current.notes.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = share,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share))
                    }
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_move_to_trash))
                    }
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

@Composable
private fun SectionCard(
    label: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}
