package com.example.safecopy.domain.journal

import com.example.safecopy.domain.model.DocumentType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

enum class ShareChannel { SHARED, SAVED_DOWNLOADS }

data class ShareLogEntry(
    val id: Long,
    val documentId: Long,
    val documentType: DocumentType,
    val recipient: String,
    val purpose: String,
    val sentAt: LocalDateTime,
    val channel: ShareChannel,
    val code: String,
)

data class ShareLogDraft(
    val documentId: Long,
    val recipient: String,
    val purpose: String,
    val channel: ShareChannel,
    val code: String,
)

interface ShareLogRepository {
    fun observeEntries(): Flow<List<ShareLogEntry>>

    suspend fun record(draft: ShareLogDraft)

    suspend fun codeExists(code: String): Boolean
}
