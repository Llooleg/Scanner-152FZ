package com.example.safecopy.processing.export

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.safecopy.data.export.CopyFileStore
import com.example.safecopy.domain.export.ExportFormat
import com.example.safecopy.domain.export.ExportOptions
import com.example.safecopy.domain.model.DocumentType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CopyExportTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val encoder = CopyEncoder()
    private val store = CopyFileStore(context)
    private val pages = List(2) {
        Bitmap.createBitmap(2000, 2400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
    }

    @After
    fun tearDown() = store.clearTemporary()

    @Test
    fun jpegPagesAreReducedAndCarryNoExif() = runBlocking {
        val files = encode(ExportFormat.JPEG, reduce = true)
        assertEquals(2, files.size)
        files.forEach { file ->
            val image = BitmapFactory.decodeByteArray(file.bytes, 0, file.bytes.size)
            assertEquals(1166 to 1400, image.width to image.height)
            assertFalse("Exif" in file.bytes.toString(Charsets.ISO_8859_1))
        }
    }

    @Test
    fun systemRendererOpensPdf() = runBlocking {
        val path = File(context.cacheDir, "export-test.pdf")
        try {
            path.writeBytes(encode(ExportFormat.PDF, reduce = false).single().bytes)
            PdfRenderer(ParcelFileDescriptor.open(path, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                assertEquals(2, pdf.pageCount)
                val out = Bitmap.createBitmap(100, 120, Bitmap.Config.ARGB_8888)
                pdf.openPage(0).use { it.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                assertTrue(Color.blue(out.getPixel(50, 60)) > 240)
            }
        } finally {
            path.delete()
        }
    }

    @Test
    fun temporaryFilesAreReadableAndThenDeleted() = runBlocking {
        val file = encode(ExportFormat.PDF, reduce = true).single()
        val uri = store.writeTemporary(listOf(file)).single()
        assertArrayEquals(file.bytes, context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        store.clearTemporary()
        assertFalse(File(context.cacheDir, "outgoing").exists())
    }

    private suspend fun encode(format: ExportFormat, reduce: Boolean) =
        encoder.encode(pages, DocumentType.PASSPORT_RF, "SC-7F3A", ExportOptions(format, reduce))
}
