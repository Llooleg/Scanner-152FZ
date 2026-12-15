package com.example.safecopy.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safecopy.R
import com.example.safecopy.domain.journal.ShareChannel
import com.example.safecopy.domain.journal.ShareLogEntry
import com.example.safecopy.domain.model.DocumentType
import com.example.safecopy.ui.theme.SafecopyTheme
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun JournalRouteScreen(viewModel: JournalViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    JournalScreen(state = state, onQueryChange = viewModel::onQueryChange)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(
    state: JournalUiState,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.journal_title), fontWeight = FontWeight.SemiBold) })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text(stringResource(R.string.journal_search)) },
                placeholder = { Text("SC-7F3A") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
            )
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                else -> JournalList(state)
            }
        }
    }
}

@Composable
private fun JournalList(state: JournalUiState) {
    val entries = state.visibleEntries
    if (entries.isEmpty()) {
        Text(
            text = stringResource(
                when {
                    state.loadFailed -> R.string.journal_load_failed
                    state.query.isNotBlank() -> R.string.journal_search_empty
                    else -> R.string.journal_empty
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        entries.groupBy { YearMonth.from(it.sentAt) }.forEach { (month, monthEntries) ->
            item(key = "month-$month") {
                Text(
                    text = month.format(MonthFormatter).replaceFirstChar { it.titlecase(RussianLocale) },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(monthEntries, key = { it.id }) { entry ->
                ShareLogCard(entry)
            }
        }
    }
}

@Composable
private fun ShareLogCard(entry: ShareLogEntry) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(entry.documentType.titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = entry.code,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = stringResource(R.string.journal_recipient, entry.recipient),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(entry.purpose, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = entry.sentAt.format(DateFormatter) + " · " + stringResource(entry.channel.titleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val ShareChannel.titleRes: Int
    get() = when (this) {
        ShareChannel.SHARED -> R.string.journal_channel_shared
        ShareChannel.SAVED_DOWNLOADS -> R.string.journal_channel_saved
    }

private val RussianLocale = Locale.forLanguageTag("ru")
private val MonthFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", RussianLocale)
private val DateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", RussianLocale)

@Preview(showBackground = true)
@Composable
private fun JournalScreenPreview() {
    SafecopyTheme {
        JournalScreen(
            state = JournalUiState(
                entries = listOf(
                    ShareLogEntry(
                        id = 1,
                        documentId = 1,
                        documentType = DocumentType.PASSPORT_RF,
                        recipient = "ИП Петров А.А.",
                        purpose = "Договор аренды квартиры",
                        sentAt = LocalDateTime.of(2026, 12, 15, 14, 30),
                        channel = ShareChannel.SHARED,
                        code = "SC-7F3A",
                    )
                ),
                isLoading = false,
            ),
            onQueryChange = {},
        )
    }
}
