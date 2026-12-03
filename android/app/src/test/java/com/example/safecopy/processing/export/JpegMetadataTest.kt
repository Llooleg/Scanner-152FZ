package com.example.safecopy.processing.export

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import javax.imageio.ImageIO

class JpegMetadataTest {

    private val clean = sampleJpeg(160, 120)

    @Test
    fun metadataAndTrailingDataAreRemoved() {
        val dirty = clean.copyOfRange(0, 2) +
            segment(0xE1, "Exif GPS-SECRET".toByteArray()) +
            segment(0xE2, "MPF-SECRET".toByteArray()) +
            segment(0xFE, "COMMENT-SECRET".toByteArray()) +
            clean.copyOfRange(2, clean.size) +
            "TRAILER-SECRET".toByteArray()
        assertTrue("SECRET" in dirty.toString(Charsets.ISO_8859_1))

        val stripped = JpegMetadata.strip(dirty)
        assertFalse("SECRET" in stripped.toString(Charsets.ISO_8859_1))
        assertArrayEquals(clean, stripped)
    }

    @Test
    fun pixelsSurvive() {
        val before = ImageIO.read(clean.inputStream())
        val after = ImageIO.read(JpegMetadata.strip(clean).inputStream())
        assertEquals(before.width to before.height, after.width to after.height)
        for (y in 0 until before.height) for (x in 0 until before.width) {
            assertEquals(before.getRGB(x, y), after.getRGB(x, y))
        }
    }

    @Test
    fun brokenInputIsRejected() {
        assertThrows(IOException::class.java) { JpegMetadata.strip("не jpeg".toByteArray()) }
        assertThrows(IOException::class.java) { JpegMetadata.strip(clean.copyOf(clean.size / 2)) }
    }
}
