package com.example.safecopy.ui.journal

import com.example.safecopy.domain.journal.ShareChannel
import com.example.safecopy.domain.journal.ShareLogEntry
import com.example.safecopy.domain.model.DocumentType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class JournalUiStateTest {

    private val entries = listOf(entry(1, "SC-7F3A"), entry(2, "SC-0001"))

    @Test
    fun emptyQueryShowsAllEntries() {
        assertEquals(entries, JournalUiState(entries = entries).visibleEntries)
    }

    @Test
    fun searchByCodeIgnoresCaseAndWhitespace() {
        val state = JournalUiState(entries = entries, query = " sc-7f ")

        assertEquals(listOf(entries.first()), state.visibleEntries)
    }

    @Test
    fun searchWithoutMatchesReturnsEmptyList() {
        val state = JournalUiState(entries = entries, query = "SC-FFFF")

        assertEquals(emptyList<ShareLogEntry>(), state.visibleEntries)
    }

    private companion object {
        fun entry(id: Long, code: String) = ShareLogEntry(
            id = id,
            documentId = 1,
            documentType = DocumentType.PASSPORT_RF,
            recipient = "Получатель",
            purpose = "Цель",
            sentAt = LocalDateTime.of(2026, 12, 15, 12, 0),
            channel = ShareChannel.SHARED,
            code = code,
        )
    }
}
