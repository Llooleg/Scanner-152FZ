package com.example.safecopy.ui.export

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safecopy.R
import com.example.safecopy.domain.export.ExportFormat
import com.example.safecopy.domain.model.DocumentType
import com.example.safecopy.domain.watermark.WatermarkDetails
import com.example.safecopy.ui.copyflow.WatermarkedCopy
import com.example.safecopy.ui.theme.SafecopyTheme
import java.time.LocalDate

/** [onIssued] вызывается перед отправкой или сохранением: код копии с этого момента считается использованным. */
@Composable
fun ExportRouteScreen(
    documentId: Long,
    documentType: DocumentType?,
    copy: WatermarkedCopy?,
    onIssued: () -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(documentId, documentType, copy) {
        if (documentType != null && copy != null) viewModel.start(documentId, documentType, copy)
    }
    LaunchedEffect(state.shareRequest) {
        state.shareRequest?.let {
            context.startActivity(it.toChooserIntent(context))
            viewModel.onShareHandled()
        }
    }
    val save = {
        onIssued()
        viewModel.onSave()
    }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save() else viewModel.onStorageDenied()
    }
    val share = { remind: Boolean ->
        onIssued()
        viewModel.onShare(remind)
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        share(granted && state.remindAfterSharing)
    }
    ExportScreen(
        state = state,
        onFormatChange = viewModel::onFormatChange,
        onReduceResolutionChange = viewModel::onReduceResolutionChange,
        onReminderChange = viewModel::onReminderChange,
        onShare = {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (state.remindAfterSharing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(permission)
            } else {
                share(state.remindAfterSharing)
            }
        },
        onSave = {
            // С Android 10 «Загрузки» доступны без разрешений.
            val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
            val allowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            if (allowed) save() else storagePermission.launch(permission)
        },
        onMessageShown = viewModel::onMessageShown,
        onBack = onBack,
        onDone = onDone,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    state: ExportUiState,
    onFormatChange: (ExportFormat) -> Unit,
    onReduceResolutionChange: (Boolean) -> Unit,
    onReminderChange: (Boolean) -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onMessageShown: () -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { stringResource(it.textRes) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onMessageShown()
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.flow_export_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(onClick = onDone) {
                        Text(stringResource(R.string.action_done), fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CopySummary(state)
                SectionTitle(stringResource(R.string.export_section_format))
                FormatPicker(state.options.format, onFormatChange)
                SectionTitle(stringResource(R.string.export_section_protection))
                ProtectionRows(state.options.reduceResolution, onReduceResolutionChange)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.export_share_reminder)) },
                    supportingContent = { Text(stringResource(R.string.export_share_reminder_summary)) },
                    trailingContent = { Switch(checked = state.remindAfterSharing, onCheckedChange = null) },
                    modifier = Modifier.clickable(enabled = !state.isBusy) { onReminderChange(!state.remindAfterSharing) },
                )
                Button(onClick = onShare, enabled = state.canExport, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.export_share))
                }
                OutlinedButton(onClick = onSave, enabled = state.canExport, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.export_save))
                }
                Text(
                    text = stringResource(R.string.export_temporary_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isBusy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun CopySummary(state: ExportUiState) {
    val details = state.details ?: return
    val type = state.documentType ?: return
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                state.thumbnail?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    stringResource(R.string.export_copy_title, stringResource(type.titleRes), details.code),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.export_recipient, details.recipient), style = MaterialTheme.typography.bodyMedium)
                Text(details.purpose, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormatPicker(selected: ExportFormat, onChange: (ExportFormat) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ExportFormat.entries.forEachIndexed { index, format ->
            SegmentedButton(
                selected = format == selected,
                onClick = { onChange(format) },
                shape = SegmentedButtonDefaults.itemShape(index, ExportFormat.entries.size),
            ) { Text(format.name) }
        }
    }
}

@Composable
private fun ProtectionRows(reduceResolution: Boolean, onReduceResolutionChange: (Boolean) -> Unit) {
    // Метка, а не переключатель: метаданные удаляются всегда.
    ListItem(
        headlineContent = { Text(stringResource(R.string.export_metadata_removed)) },
        supportingContent = { Text(stringResource(R.string.export_metadata_summary)) },
        trailingContent = {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.export_reduce)) },
        supportingContent = { Text(stringResource(R.string.export_reduce_summary)) },
        trailingContent = { Switch(checked = reduceResolution, onCheckedChange = null) },
        modifier = Modifier.clickable { onReduceResolutionChange(!reduceResolution) },
    )
}

private val ExportMessage.textRes: Int
    get() = when (this) {
        ExportMessage.Saved -> R.string.export_saved
        ExportMessage.SaveFailed -> R.string.export_save_failed
        ExportMessage.ShareFailed -> R.string.export_share_failed
        ExportMessage.StorageDenied -> R.string.export_storage_denied
    }

@Preview(showBackground = true)
@Composable
private fun ExportScreenPreview() {
    SafecopyTheme {
        ExportScreen(
            state = ExportUiState(
                documentType = DocumentType.PASSPORT_RF,
                details = WatermarkDetails("SC-7F3A", LocalDate.of(2026, 9, 26), "ИП Петров А.А.", "Договор аренды квартиры"),
            ),
            onFormatChange = {},
            onReduceResolutionChange = {},
            onReminderChange = {},
            onShare = {},
            onSave = {},
            onMessageShown = {},
            onBack = {},
            onDone = {},
        )
    }
}
