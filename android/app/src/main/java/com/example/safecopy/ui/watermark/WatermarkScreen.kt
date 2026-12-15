package com.example.safecopy.ui.watermark

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safecopy.R
import com.example.safecopy.domain.watermark.WatermarkDetails
import com.example.safecopy.ui.copyflow.WatermarkedCopy
import com.example.safecopy.ui.theme.SafecopyTheme
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun WatermarkRouteScreen(
    pages: List<Bitmap>,
    savedDetails: WatermarkDetails?,
    issuedCode: String?,
    onDetailsChange: (WatermarkDetails) -> Unit,
    onBack: () -> Unit,
    onWatermarked: (WatermarkedCopy) -> Unit,
    viewModel: WatermarkViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(pages, issuedCode) {
        viewModel.start(pages, savedDetails)
        issuedCode?.let(viewModel::onCodeIssued)
    }
    val currentOnDetailsChange by rememberUpdatedState(onDetailsChange)
    LaunchedEffect(state.details) { state.details?.let { currentOnDetailsChange(it) } }
    val currentOnWatermarked by rememberUpdatedState(onWatermarked)
    LaunchedEffect(state.rendered) {
        state.rendered?.let {
            currentOnWatermarked(it)
            viewModel.onRenderedHandled()
        }
    }
    // PickContact — это ACTION_PICK: доступ только к выбранному контакту, без READ_CONTACTS.
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        uri?.let(viewModel::onContactPicked)
    }
    WatermarkScreen(
        state = state,
        onBack = onBack,
        onNext = viewModel::onNext,
        onRecipientChange = viewModel::onRecipientChange,
        onPickContact = {
            try {
                contactPicker.launch(null)
            } catch (_: ActivityNotFoundException) {
                viewModel.onContactFailed()
            }
        },
        onPurposeChange = viewModel::onPurposeChange,
        onOpacityChange = viewModel::onOpacityChange,
        onPageSelected = viewModel::onPageSelected,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatermarkScreen(
    state: WatermarkUiState,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onRecipientChange: (String) -> Unit,
    onPickContact: () -> Unit,
    onPurposeChange: (String) -> Unit,
    onOpacityChange: (Int) -> Unit,
    onPageSelected: (Int) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.flow_watermark_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(onClick = onNext, enabled = state.canProceed) {
                        Text(stringResource(R.string.action_next), fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            state.details?.let { details ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.codeFailed) {
                        Text(
                            text = stringResource(R.string.watermark_code_failed),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    PagePreview(state, onPageSelected)
                    DetailsForm(
                        details = details,
                        contactFailed = state.contactFailed,
                        onRecipientChange = onRecipientChange,
                        onPickContact = onPickContact,
                        onPurposeChange = onPurposeChange,
                    )
                    OpacitySlider(details.opacityPercent, onOpacityChange)
                    if (!details.isComplete) {
                        Text(
                            text = stringResource(R.string.watermark_incomplete),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (state.details == null && state.codeFailed) {
                Text(
                    text = stringResource(R.string.watermark_code_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            } else if ((state.details == null && !state.codeFailed) || state.isRendering) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun PagePreview(state: WatermarkUiState, onPageSelected: (Int) -> Unit) {
    if (state.pageCount > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(state.pageCount) { index ->
                FilterChip(
                    selected = index == state.currentPage,
                    onClick = { onPageSelected(index) },
                    label = { Text(stringResource(R.string.mask_page, index + 1)) },
                )
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(280.dp),
        contentAlignment = Alignment.Center,
    ) {
        state.preview?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = stringResource(R.string.scan_page_number, state.currentPage + 1),
                contentScale = ContentScale.Fit,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Composable
private fun DetailsForm(
    details: WatermarkDetails,
    contactFailed: Boolean,
    onRecipientChange: (String) -> Unit,
    onPickContact: () -> Unit,
    onPurposeChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = details.recipient,
        onValueChange = onRecipientChange,
        label = { Text(stringResource(R.string.watermark_recipient)) },
        trailingIcon = {
            IconButton(onClick = onPickContact) {
                Icon(Icons.Outlined.Person, contentDescription = stringResource(R.string.watermark_pick_contact))
            }
        },
        supportingText = if (contactFailed) {
            { Text(stringResource(R.string.watermark_contact_failed)) }
        } else {
            null
        },
        isError = contactFailed,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = details.purpose,
        onValueChange = onPurposeChange,
        label = { Text(stringResource(R.string.watermark_purpose)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    // Дата и код подставляются приложением и не редактируются.
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = details.formattedDate,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.watermark_date)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = details.code,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.watermark_code)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OpacitySlider(percent: Int, onChange: (Int) -> Unit) {
    val label = stringResource(R.string.watermark_opacity)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.watermark_opacity_value, percent), style = MaterialTheme.typography.bodyMedium)
        }
        Slider(
            value = percent.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = WatermarkDetails.MIN_OPACITY.toFloat()..WatermarkDetails.MAX_OPACITY.toFloat(),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun WatermarkScreenPreview() {
    SafecopyTheme {
        WatermarkScreen(
            state = WatermarkUiState(
                details = WatermarkDetails("SC-7F3A", LocalDate.of(2026, 9, 26), "ИП Петров А.А.", "Договор аренды квартиры"),
                pageCount = 1,
            ),
            onBack = {},
            onNext = {},
            onRecipientChange = {},
            onPickContact = {},
            onPurposeChange = {},
            onOpacityChange = {},
            onPageSelected = {},
        )
    }
}
