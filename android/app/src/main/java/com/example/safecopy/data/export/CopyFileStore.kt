package com.example.safecopy.data.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.example.safecopy.domain.export.ExportFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

/**
 * Файлы готовой копии: временные для «Поделиться» (доступны через FileProvider) и сохранённые в «Загрузки».
 * Android не сообщает, когда получатель дочитал файл, поэтому временные файлы удаляются при закрытии экрана
 * экспорта, а оставшиеся после сбоя — при следующем входе.
 */
class CopyFileStore @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val directory get() = File(context.cacheDir, DIRECTORY)

    suspend fun writeTemporary(files: List<ExportFile>): List<Uri> = withContext(Dispatchers.IO) {
        // Отдельный каталог на каждую отправку: повтор не перезаписывает файл, который ещё читают.
        val target = File(directory, UUID.randomUUID().toString())
        try {
            if (!target.mkdirs()) throw IOException("Не удалось создать временный каталог")
            val uris = files.map { file ->
                val path = File(target, file.name).apply { writeBytes(file.bytes) }
                FileProvider.getUriForFile(context, "${context.packageName}.files", path)
            }
            ensureActive()
            uris
        } catch (e: Exception) {
            target.deleteRecursively()
            throw e
        }
    }

    fun clearTemporary(requireSuccess: Boolean = false) {
        val removed = directory.deleteRecursively()
        if (requireSuccess && !removed) throw IOException("Не удалось удалить все временные копии")
    }

    /** На Android 8–9 нужно выданное разрешение WRITE_EXTERNAL_STORAGE. */
    suspend fun saveToDownloads(files: List<ExportFile>) = withContext(Dispatchers.IO) {
        files.forEach { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveWithMediaStore(it) else saveDirectly(it) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveWithMediaStore(file: ExportFile) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, file.mimeType)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Не удалось создать файл в «Загрузках»")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("Не удалось открыть файл в «Загрузках»"))
                .use { it.write(file.bytes) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun saveDirectly(file: ExportFile) {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        downloads.mkdirs()
        val name = File(file.name)
        val target = generateSequence(0) { it + 1 }
            .map { n -> if (n == 0) name.name else "${name.nameWithoutExtension} ($n).${name.extension}" }
            .map { File(downloads, it) }
            .first { !it.exists() }
        try {
            target.writeBytes(file.bytes)
        } catch (e: IOException) {
            target.delete()
            throw e
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(file.mimeType), null)
    }

    private companion object {
        /** Совпадает с res/xml/file_paths.xml. */
        const val DIRECTORY = "outgoing"
    }
}
