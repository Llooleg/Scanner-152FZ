package com.example.safecopy.processing.export

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Страница PDF: цветной (RGB) JPEG и его размеры в пикселях. */
class JpegPage(val jpeg: ByteArray, val width: Int, val height: Int)

/**
 * Собирает PDF, где каждая страница — один JPEG. Системный PdfDocument кладёт Bitmap без потерь,
 * и файл получается в десятки раз больше. Словарь Info не пишется: в файле нет ни даты, ни названия программы.
 */
object JpegPdfWriter {

    /** Длинная сторона страницы — как у A4, в пунктах. */
    private const val LONG_SIDE_POINTS = 842f
    private const val FIRST_PAGE_OBJECT = 3
    private const val OBJECTS_PER_PAGE = 3

    fun write(pages: List<JpegPage>): ByteArray {
        require(pages.isNotEmpty()) { "PDF без страниц" }
        val out = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()

        fun text(value: String) = out.write(value.toByteArray(Charsets.ISO_8859_1))
        fun obj(dictionary: String, stream: ByteArray? = null) {
            offsets += out.size()
            text("${offsets.size} 0 obj\n$dictionary\n")
            if (stream != null) {
                text("stream\n")
                out.write(stream)
                text("\nendstream\n")
            }
            text("endobj\n")
        }

        text("%PDF-1.4\n%âãÏÓ\n")
        val pageIds = pages.indices.map { FIRST_PAGE_OBJECT + it * OBJECTS_PER_PAGE }
        obj("<< /Type /Catalog /Pages 2 0 R >>")
        obj("<< /Type /Pages /Count ${pages.size} /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] >>")
        pages.forEachIndexed { index, page ->
            val id = pageIds[index]
            val scale = LONG_SIDE_POINTS / maxOf(page.width, page.height)
            val width = (page.width * scale).roundToInt().coerceAtLeast(1)
            val height = (page.height * scale).roundToInt().coerceAtLeast(1)
            obj(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $width $height] " +
                    "/Resources << /XObject << /Im ${id + 2} 0 R >> >> /Contents ${id + 1} 0 R >>",
            )
            val content = "q $width 0 0 $height 0 0 cm /Im Do Q".toByteArray(Charsets.ISO_8859_1)
            obj("<< /Length ${content.size} >>", content)
            obj(
                "<< /Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.size} >>",
                page.jpeg,
            )
        }

        val xref = out.size()
        text("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { text("${it.toString().padStart(10, '0')} 00000 n \n") }
        text("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }
}
