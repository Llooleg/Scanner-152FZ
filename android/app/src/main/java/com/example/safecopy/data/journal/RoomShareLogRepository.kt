package com.example.safecopy.data.journal

import com.example.safecopy.data.db.ShareLogEntity
import com.example.safecopy.data.db.ShareLogSummary
import com.example.safecopy.data.db.VaultDatabase
import com.example.safecopy.domain.journal.ShareChannel
import com.example.safecopy.domain.journal.ShareLogDraft
import com.example.safecopy.domain.journal.ShareLogEntry
import com.example.safecopy.domain.journal.ShareLogRepository
import com.example.safecopy.domain.model.DocumentType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

class RoomShareLogRepository(
    private val vault: VaultDatabase,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) : ShareLogRepository {
    private val dao get() = vault.get().shareLogDao()

    override fun observeEntries(): Flow<List<ShareLogEntry>> =
        flow { emitAll(dao.observeEntries()) }
            .map { entries -> entries.map { it.toEntry() } }
            .flowOn(ioDispatcher)

    override suspend fun record(draft: ShareLogDraft) = withContext(ioDispatcher) {
        dao.insert(
            ShareLogEntity(
                documentId = draft.documentId,
                recipient = draft.recipient,
                purpose = draft.purpose,
                sentAt = clock(),
                channel = draft.channel.name,
                code = draft.code,
            )
        )
        Unit
    }

    override suspend fun codeExists(code: String): Boolean = withContext(ioDispatcher) {
        dao.codeExists(code)
    }

    private fun ShareLogSummary.toEntry() = ShareLogEntry(
        id = id,
        documentId = documentId,
        documentType = DocumentType.entries.firstOrNull { it.name == documentType } ?: DocumentType.OTHER,
        recipient = recipient,
        purpose = purpose,
        sentAt = Instant.ofEpochMilli(sentAt).atZone(ZoneId.systemDefault()).toLocalDateTime(),
        channel = ShareChannel.valueOf(channel),
        code = code,
    )
}
