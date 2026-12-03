package com.example.safecopy.processing.watermark

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.safecopy.domain.watermark.WatermarkDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class WatermarkRendererTest {

    private val details = WatermarkDetails(
        code = "SC-7F3A",
        date = LocalDate.of(2026, 9, 26),
        recipient = "ИП Петров А.А.",
        purpose = "Договор аренды квартиры",
    )

    @Test
    fun originalIsNotModified() {
        val page = whitePage(600, 800)
        val out = WatermarkRenderer.render(page, details)
        assertTrue(page.allPixels().all { it == Color.WHITE })
        assertEquals(page.width to page.height, out.width to out.height)
    }

    /** Знак есть в каждой клетке страницы, в том числе в углах, при любых пропорциях и длине текста. */
    @Test
    fun markCoversWholePage() {
        val long = details.copy(recipient = "Щ".repeat(60), purpose = "Ш".repeat(60))
        val short = details.copy(recipient = "А", purpose = "Б")
        for ((width, height) in listOf(1000 to 1400, 1400 to 1000, 600 to 2400, 2400 to 600)) {
            for (mark in listOf(details, long, short)) {
                val out = WatermarkRenderer.render(whitePage(width, height), mark)
                val cell = width / 6
                val pixels = IntArray(cell * cell)
                for (top in 0..height - cell step cell) for (left in 0..width - cell step cell) {
                    out.getPixels(pixels, 0, cell, left, top, cell, cell)
                    assertTrue("$width×$height: пусто в ($left, $top)", pixels.any { it != Color.WHITE })
                }
            }
        }
    }

    /** Плотность штриха соответствует выбранному проценту: на белом R = 255 − (255 − 14) · процент. */
    @Test
    fun opacityMatchesPercent() {
        for (percent in listOf(20, 40, 60)) {
            val out = WatermarkRenderer.render(whitePage(2000, 2000), details.copy(opacityPercent = percent))
            val pixels = out.allPixels()
            assertEquals(255f - 241f * percent / 100, pixels.minOf(Color::red).toFloat(), 3f)
            assertTrue("Остались прозрачные пиксели", pixels.all { Color.alpha(it) == 255 })
        }
    }

    private fun whitePage(width: Int, height: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    private fun Bitmap.allPixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
}
