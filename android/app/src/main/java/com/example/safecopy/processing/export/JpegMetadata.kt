package com.example.safecopy.processing.export

import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Удаляет из JPEG служебные сегменты: EXIF и XMP (APP1), профили (APP2), прочие APPn и комментарии.
 * Остаются только JFIF (APP0), Adobe (APP14, нужен для цветов) и сами пиксели. Всё после конца изображения
 * отбрасывается. Bitmap.compress EXIF и так не пишет — это гарантия, которая не зависит от версии Android.
 */
object JpegMetadata {

    fun strip(jpeg: ByteArray): ByteArray {
        if (jpeg.size < 4 || jpeg.at(0) != MARKER || jpeg.at(1) != SOI) throw IOException("Это не JPEG")
        val out = ByteArrayOutputStream(jpeg.size)
        out.write(jpeg, 0, 2)
        var pos = 2
        while (true) {
            if (jpeg.at(pos) != MARKER) throw IOException("Повреждённый JPEG")
            val type = jpeg.at(pos + 1)
            if (type == MARKER) { // заполняющий байт перед маркером
                pos++
                continue
            }
            if (type == EOI) {
                out.write(jpeg, pos, 2)
                return out.toByteArray()
            }
            val end = pos + 2 + (jpeg.at(pos + 2) shl 8 or jpeg.at(pos + 3))
            if (end > jpeg.size || end < pos + 4) throw IOException("Повреждённый JPEG")
            if (!isMetadata(type)) out.write(jpeg, pos, end - pos)
            pos = end
            if (type == SOS) {
                val scanEnd = findScanEnd(jpeg, pos)
                out.write(jpeg, pos, scanEnd - pos)
                pos = scanEnd
            }
        }
    }

    private fun isMetadata(type: Int) = type == COM || (type in APP1..APP15 && type != APP14)

    /** Сжатые данные идут до первого маркера, который не является ни экранированным 0xFF, ни RSTn. */
    private fun findScanEnd(jpeg: ByteArray, start: Int): Int {
        var pos = start
        while (true) {
            if (jpeg.at(pos) == MARKER) {
                val next = jpeg.at(pos + 1)
                if (next != 0 && next !in RST0..RST7) return pos
                pos += 2
            } else {
                pos++
            }
        }
    }

    private fun ByteArray.at(index: Int): Int =
        getOrNull(index)?.let { it.toInt() and 0xFF } ?: throw IOException("JPEG обрывается")

    private const val MARKER = 0xFF
    private const val SOI = 0xD8
    private const val EOI = 0xD9
    private const val SOS = 0xDA
    private const val COM = 0xFE
    private const val APP1 = 0xE1
    private const val APP14 = 0xEE
    private const val APP15 = 0xEF
    private const val RST0 = 0xD0
    private const val RST7 = 0xD7
}
