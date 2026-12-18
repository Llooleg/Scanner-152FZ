package com.example.safecopy.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safecopy.R
import com.example.safecopy.domain.settings.SecuritySettings
import com.example.safecopy.domain.watermark.WatermarkTemplate
import com.example.safecopy.ui.auth.BiometricPromptEffect
import com.example.safecopy.ui.theme.SafecopyTheme

@Composable
fun SettingsRouteScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = when (state.message) {
        SettingsMessage.BiometricUnavailable -> stringResource(R.string.settings_biometric_unavailable)
        SettingsMessage.BiometricFailed -> stringResource(R.string.settings_biometric_failed)
        SettingsMessage.WipeFailed -> stringResource(R.string.settings_wipe_failed)
        SettingsMessage.StorageCleared -> stringResource(R.string.settings_storage_cleared)
        SettingsMessage.ClearStorageFailed -> stringResource(R.string.settings_clear_storage_failed)
        null -> null
    }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.onMessageShown()
        }
    }
    LaunchedEffect(state.backupMessage) {
        state.backupMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onBackupMessageShown()
        }
    }
    BiometricPromptEffect(
        request = state.biometricRequest,
        onAuthenticated = viewModel::onBiometricAuthenticated,
        onError = viewModel::onBiometricError,
    )
    SettingsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBiometricChange = viewModel::setBiometricEnabled,
        onAutoLockChange = viewModel::setAutoLockMinutes,
        onBlockScreenshotsChange = viewModel::setBlockScreenshots,
        onHideInRecentsChange = viewModel::setHideInRecents,
        onWatermarkTemplateSave = viewModel::setWatermarkTemplate,
        onDeleteData = viewModel::deleteData,
        onExportBackup = viewModel::exportBackup,
        onImportBackup = viewModel::importBackup,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBiometricChange: (Boolean) -> Unit,
    onAutoLockChange: (Int) -> Unit,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    onHideInRecentsChange: (Boolean) -> Unit,
    onWatermarkTemplateSave: (WatermarkTemplate) -> Boolean,
    onDeleteData: (SettingsDeletion) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var showAutoLockPicker by rememberSaveable { mutableStateOf(false) }
    var showWatermarkEditor by rememberSaveable { mutableStateOf(false) }
    var pendingDeletion by rememberSaveable { mutableStateOf<SettingsDeletion?>(null) }

    // ЛАУНЧЕРЫ ДЛЯ БЭКАПА — добавлено
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(onExportBackup) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportBackup) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.SemiBold) })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(R.string.settings_section_security).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            SwitchRow(
                title = stringResource(R.string.settings_biometric),
                summary = stringResource(R.string.settings_biometric_summary),
                checked = state.biometricEnabled,
                onCheckedChange = onBiometricChange,
            )
            NavRow(
                title = stringResource(R.string.settings_autolock),
                summary = stringResource(R.string.settings_autolock_summary, state.autoLockMinutes),
                onClick = { showAutoLockPicker = true },
            )
            SwitchRow(
                title = stringResource(R.string.settings_block_screenshots),
                summary = stringResource(R.string.settings_block_screenshots_summary),
                checked = state.blockScreenshots,
                onCheckedChange = onBlockScreenshotsChange,
            )
            SwitchRow(
                title = stringResource(R.string.settings_hide_recents),
                summary = stringResource(R.string.settings_hide_recents_summary),
                checked = state.hideInRecents,
                onCheckedChange = onHideInRecentsChange,
            )
            NavRow(
                title = stringResource(R.string.settings_watermark_template),
                summary = state.watermarkTemplate.pattern,
                onClick = { showWatermarkEditor = true },
            )

            // БЭКАП — заменено (была заглушка TODO)
            NavRow(
                title = stringResource(R.string.settings_backup),
                summary = stringResource(R.string.settings_backup_summary),
                onClick = { exportLauncher.launch("safecopy_backup.scbak") },
            )
            NavRow(
                title = stringResource(R.string.settings_restore),
                summary = stringResource(R.string.settings_restore_summary),
                onClick = { importLauncher.launch(arrayOf("application/octet-stream")) },
            )

            NavRow(
                title = stringResource(R.string.settings_clear_storage),
                summary = stringResource(R.string.settings_clear_storage_summary),
                titleColor = MaterialTheme.colorScheme.error,
                onClick = { pendingDeletion = SettingsDeletion.Storage },
            )
            NavRow(
                title = stringResource(R.string.settings_wipe),
                summary = stringResource(R.string.settings_wipe_summary),
                titleColor = MaterialTheme.colorScheme.error,
                onClick = { pendingDeletion = SettingsDeletion.AppData },
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                text = stringResource(R.string.settings_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }

    if (showAutoLockPicker) {
        AutoLockPickerDialog(
            currentMinutes = state.autoLockMinutes,
            onSelect = {
                onAutoLockChange(it)
                showAutoLockPicker = false
            },
            onDismiss = { showAutoLockPicker = false },
        )
    }

    if (showWatermarkEditor) {
        WatermarkTemplateDialog(
            currentTemplate = state.watermarkTemplate,
            onSave = onWatermarkTemplateSave,
            onDismiss = { showWatermarkEditor = false },
        )
    }

    val deletion = state.deletionInProgress ?: pendingDeletion
    if (deletion != null) {
        val isWorking = state.deletionInProgress != null
        val title = if (deletion == SettingsDeletion.Storage) R.string.settings_clear_storage else R.string.settings_wipe
        val description = when (deletion) {
            SettingsDeletion.Storage ->
                if (isWorking) R.string.settings_clear_storage_working else R.string.settings_clear_storage_confirm
            SettingsDeletion.AppData ->
                if (isWorking) R.string.settings_wipe_working else R.string.settings_wipe_confirm
        }
        AlertDialog(
            onDismissRequest = {
                if (!isWorking) pendingDeletion = null
            },
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(description)) },
            confirmButton = {
                if (!isWorking) {
                    TextButton(onClick = {
                        pendingDeletion = null
                        onDeleteData(deletion)
                    }) {
                        Text(stringResource(R.string.settings_wipe_action), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                if (!isWorking) {
                    TextButton(onClick = { pendingDeletion = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            },
        )
    }
}

@Composable
private fun WatermarkTemplateDialog(
    currentTemplate: WatermarkTemplate,
    onSave: (WatermarkTemplate) -> Boolean,
    onDismiss: () -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(currentTemplate.pattern) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    val template = remember(draft) { WatermarkTemplate.parse(draft) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_watermark_template)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        saveFailed = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.settings_watermark_editor_label)) },
                    isError = template == null || saveFailed,
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Text(
                            if (saveFailed) stringResource(R.string.settings_watermark_save_failed)
                            else stringResource(R.string.settings_watermark_rules, WatermarkTemplate.MAX_LENGTH)
                        )
                    },
                )
                TextButton(onClick = {
                    draft = WatermarkTemplate.DEFAULT.pattern
                    saveFailed = false
                }) {
                    Text(stringResource(R.string.settings_watermark_reset))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = template != null,
                onClick = {
                    if (template != null) {
                        if (onSave(template)) onDismiss() else saveFailed = true
                    }
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun AutoLockPickerDialog(
    currentMinutes: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_autolock_dialog_title)) },
        text = {
            Column {
                SecuritySettings.AUTO_LOCK_OPTIONS.forEach { minutes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = minutes == currentMinutes,
                                onClick = { onSelect(minutes) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = minutes == currentMinutes, onClick = null)
                        Text(
                            text = pluralStringResource(R.plurals.settings_autolock_minutes, minutes, minutes),
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.clickable { onCheckedChange(!checked) },
    )
}

@Composable
private fun NavRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
    titleColor: Color = Color.Unspecified,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null) },
        colors = if (titleColor != Color.Unspecified) {
            ListItemDefaults.colors(headlineColor = titleColor)
        } else {
            ListItemDefaults.colors()
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    SafecopyTheme {
        SettingsScreen(
            state = SettingsUiState(),
            onBiometricChange = {},
            onAutoLockChange = {},
            onBlockScreenshotsChange = {},
            onHideInRecentsChange = {},
            onWatermarkTemplateSave = { true },
            onDeleteData = {},
            onExportBackup = {},
            onImportBackup = {},
        )
    }
}