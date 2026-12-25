package com.example.savepass.ui.edit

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.savepass.R
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.ui.common.PasswordStrengthIndicator
import com.example.savepass.ui.common.VaultIcon
import com.example.savepass.ui.detail.categoryNameRes

/**
 * Create/edit record screen with the integrated password generator
 * (length 8–64, character sets, strength indicator).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditScreen(
    entryId: String?,
    onDone: () -> Unit,
    viewModel: EntryEditViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    var showPassword by remember { mutableStateOf(false) }
    var categoryMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        if (saved) onDone()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.isNew) R.string.edit_new_title else R.string.edit,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::save) {
                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VaultIcon(
                    title = state.title.ifBlank { "?" },
                    iconPath = state.iconPath,
                    size = 56.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.edit_icon),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row {
                        if (state.iconFetching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            TextButton(onClick = viewModel::fetchIcon) {
                                Text(stringResource(R.string.edit_icon_fetch))
                            }
                        }
                        if (state.iconPath != null) {
                            TextButton(onClick = viewModel::clearIcon) {
                                Text(stringResource(R.string.edit_icon_reset))
                            }
                        }
                    }
                    if (state.iconMissing) {
                        Text(
                            text = stringResource(R.string.edit_icon_not_found),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.edit_title_hint)) },
                isError = state.titleError,
                supportingText = if (state.titleError) {
                    { Text(stringResource(R.string.edit_title_required)) }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.login,
                onValueChange = viewModel::onLoginChange,
                label = { Text(stringResource(R.string.edit_login_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            val transformation = if (showPassword) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            }
            OutlinedTextField(
                value = state.password,
                onValueChange = viewModel::onPasswordChange,
                label = { Text(stringResource(R.string.edit_password_hint)) },
                singleLine = true,
                visualTransformation = transformation,
                trailingIcon = {
                    Row {
                        IconButton(onClick = viewModel::toggleGenerator) {
                            Icon(
                                Icons.Default.AutoFixHigh,
                                contentDescription = stringResource(R.string.cd_generate),
                            )
                        }
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.cd_hide_password else R.string.cd_show_password,
                                ),
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            PasswordStrengthIndicator(password = state.password)

            androidx.compose.animation.AnimatedVisibility(visible = state.showGenerator) {
                GeneratorPanel(
                    state = state,
                    onOptionsChange = viewModel::onGeneratorOptionsChange,
                    onRegenerate = viewModel::regenerate,
                    onUse = viewModel::useGeneratedPassword,
                )
            }

            OutlinedTextField(
                value = state.url,
                onValueChange = viewModel::onUrlChange,
                label = { Text(stringResource(R.string.edit_url_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Box {
                OutlinedButton(onClick = { categoryMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.edit_category_label) + ": " + stringResource(categoryNameRes(state.category)))
                }
                DropdownMenu(expanded = categoryMenuOpen, onDismissRequest = { categoryMenuOpen = false }) {
                    EntryCategory.entries.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(stringResource(categoryNameRes(category))) },
                            onClick = {
                                viewModel.onCategoryChange(category)
                                categoryMenuOpen = false
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.tagsInput,
                onValueChange = viewModel::onTagsChange,
                label = { Text(stringResource(R.string.edit_tags_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.edit_notes_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GeneratorPanel(
    state: EditUiState,
    onOptionsChange: (com.example.savepass.domain.security.GeneratorOptions) -> Unit,
    onRegenerate: () -> Unit,
    onUse: () -> Unit,
) {
    val options = state.generatorOptions
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.gen_length, options.length),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = options.length.toFloat(),
            onValueChange = { length ->
                onOptionsChange(options.copy(length = length.toInt().coerceIn(8, 64)))
            },
            valueRange = 8f..64f,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = options.lowercase,
                onClick = { onOptionsChange(options.copy(lowercase = !options.lowercase)) },
                label = { Text(stringResource(R.string.gen_lowercase)) },
            )
            FilterChip(
                selected = options.uppercase,
                onClick = { onOptionsChange(options.copy(uppercase = !options.uppercase)) },
                label = { Text(stringResource(R.string.gen_uppercase)) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = options.digits,
                onClick = { onOptionsChange(options.copy(digits = !options.digits)) },
                label = { Text(stringResource(R.string.gen_digits)) },
            )
            FilterChip(
                selected = options.symbols,
                onClick = { onOptionsChange(options.copy(symbols = !options.symbols)) },
                label = { Text(stringResource(R.string.gen_symbols)) },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = options.excludeAmbiguous,
                onCheckedChange = { checked -> onOptionsChange(options.copy(excludeAmbiguous = checked)) },
            )
            Text(stringResource(R.string.gen_exclude_ambiguous), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
            value = state.generatedPassword,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.edit_generate_password)) },
            trailingIcon = {
                IconButton(onClick = onRegenerate) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.edit_regenerate))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        PasswordStrengthIndicator(password = state.generatedPassword)
        Button(onClick = onUse, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.edit_use_password))
        }
    }
}
