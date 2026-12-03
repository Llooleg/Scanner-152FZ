package com.example.safecopy.processing.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class JpegPdfWriterTest {

    private val pages = listOf(
        JpegPage(sampleJpeg(1000, 1400), 1000, 1400),
        JpegPage(sampleJpeg(800, 500), 800, 500),
    )
    private val bytes = JpegPdfWriter.write(pages)
    private val text = bytes.toString(Charsets.ISO_8859_1)

    @Test
    fun crossReferencesPointAtObjects() {
        val xref = Regex("startxref\n(\\d+)\n%%EOF\n$").find(text)!!.groupValues[1].toInt()
        assertTrue(text.startsWith("xref\n0 9\n", xref))
        val offsets = Regex("(\\d{10}) 00000 n \n").findAll(text, xref).map { it.groupValues[1].toInt() }.toList()
        assertEquals(8, offsets.size)
        offsets.forEachIndexed { i, offset -> assertTrue("объект ${i + 1}", text.startsWith("${i + 1} 0 obj\n", offset)) }
    }

    @Test
    fun pagesKeepProportionsAndImages() {
        assertTrue("/Count 2" in text)
        assertTrue("/MediaBox [0 0 601 842]" in text)
        assertTrue("/MediaBox [0 0 842 526]" in text)
        pages.forEach { assertTrue(it.jpeg.toString(Charsets.ISO_8859_1) in text) }
    }

    @Test
    fun fileHasNoInfoDictionary() {
        listOf("/Info", "/Producer", "/Creator", "/CreationDate", "/Metadata").forEach { assertFalse(it, it in text) }
    }

    @Test
    fun emptyDocumentIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { JpegPdfWriter.write(emptyList()) }
    }
}
