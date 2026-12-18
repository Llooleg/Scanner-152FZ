package com.example.safecopy.data.backup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.safecopy.data.crypto.AesGcm
import com.example.safecopy.data.crypto.SealedBox
import com.example.safecopy.data.crypto.VaultKeys
import com.example.safecopy.domain.auth.SessionManager
import com.example.safecopy.domain.documents.DocumentRepository
import com.example.safecopy.domain.model.DocumentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject

class BackupManager @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val sessionManager: SessionManager,
    private val context: Context
) {
    suspend fun exportBackup(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val documents = documentRepository.observeDocuments().first()
            val masterKey = sessionManager.requireMasterKey()
            val filesKey = VaultKeys.filesKey(masterKey)

            val backups = documents.map { doc ->
                val pages = documentRepository.loadPages(doc.id)
                val jpegPages = pages.map { it.compressToJpeg() }
                BackupContainer.DocumentBackup(doc.id, doc.type.name, jpegPages)
            }

            val outputStream = ByteArrayOutputStream()
            BackupContainer.write(backups, outputStream)
            val rawData = outputStream.toByteArray()

            val sealed = AesGcm.encrypt(filesKey, rawData)
            val encrypted = sealed.toBytes()

            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(encrypted)
            } ?: throw IOException("Не удалось открыть поток записи")

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importBackup(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val encrypted = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("Не удалось прочитать файл")

            val masterKey = sessionManager.requireMasterKey()
            val filesKey = VaultKeys.filesKey(masterKey)

            val sealed = SealedBox.fromBytes(encrypted)
            val rawData = AesGcm.decrypt(filesKey, sealed)

            val backups = BackupContainer.read(rawData.inputStream())

            for (backup in backups) {
                val bitmaps = backup.pages.map { jpegBytes ->
                    BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                        ?: throw IOException("Не удалось декодировать страницу")
                }
                documentRepository.save(
                    DocumentType.valueOf(backup.type),
                    bitmaps
                )
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun Bitmap.compressToJpeg(): ByteArray =
        ByteArrayOutputStream().use { out ->
            if (!compress(Bitmap.CompressFormat.JPEG, 95, out)) throw IOException("Не удалось сжать страницу")
            out.toByteArray()
        }
}