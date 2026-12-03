package com.example.safecopy.processing.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.example.safecopy.domain.export.CopyFileNames
import com.example.safecopy.domain.export.ExportFile
import com.example.safecopy.domain.export.ExportFormat
import com.example.safecopy.domain.export.ExportOptions
import com.example.safecopy.domain.model.DocumentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject

/** Кодирует страницы готовой копии в PDF или JPEG без метаданных. */
class CopyEncoder @Inject constructor() {

    suspend fun encode(
        pages: List<Bitmap>,
        type: DocumentType,
        code: String,
        options: ExportOptions,
    ): List<ExportFile> = withContext(Dispatchers.Default) {
        val jpegs = pages.map { page ->
            ensureActive()
            page.toJpegPage(if (options.reduceResolution) REDUCED_SIDE else Int.MAX_VALUE)
        }
        val contents = when (options.format) {
            ExportFormat.PDF -> listOf(JpegPdfWriter.write(jpegs))
            ExportFormat.JPEG -> jpegs.map { it.jpeg }
        }
        CopyFileNames.create(type, code, options.format, pages.size).zip(contents) { name, bytes ->
            ExportFile(name, options.format.mimeType, bytes)
        }
    }

    /**
     * Страница перерисовывается на чистый sRGB-холст. Так в файл не попадает карта яркости Ultra HDR
     * (Android 14+): она осталась бы от исходного фото, без маски и водяного знака.
     */
    private fun Bitmap.toJpegPage(maxSide: Int): JpegPage {
        val factor = (maxSide.toFloat() / maxOf(width, height)).coerceAtMost(1f)
        val outWidth = (width * factor).toInt().coerceAtLeast(1)
        val outHeight = (height * factor).toInt().coerceAtLeast(1)
        val flat = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        try {
            Canvas(flat).apply {
                drawColor(Color.WHITE)
                drawBitmap(this@toJpegPage, null, Rect(0, 0, outWidth, outHeight), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val out = ByteArrayOutputStream()
            if (!flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) throw IOException("Не удалось сжать страницу")
            return JpegPage(JpegMetadata.strip(out.toByteArray()), outWidth, outHeight)
        } finally {
            flat.recycle()
        }
    }

    private companion object {
        const val JPEG_QUALITY = 85

        /** Длинная сторона при пониженном разрешении: текст читается, а править изображение неудобно. */
        const val REDUCED_SIDE = 1400
    }
}
