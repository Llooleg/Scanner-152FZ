package com.example.safecopy.domain.recognition

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrNoiseFilterTest {

    private val text = line("Место рождения ГОР МОСКВА", 0.1f, 0.5f, 0.01f, 0.02f, 0)

    private fun cleaned(vararg extra: OcrWord) =
        OcrNoiseFilter.clean(page(1.4f, text, extra.toList())).words.map { it.text }

    @Test
    fun `normal text survives`() {
        assertEquals(text.map { it.text }, cleaned())
    }

    @Test
    fun `low confidence garbage is dropped`() {
        assertEquals(text.map { it.text }, cleaned(word("ЖЖЖ", 0.5f, 0.6f, 0.6f, 0.62f, line = 1, confidence = 12f)))
    }

    @Test
    fun `huge and tall words are dropped`() {
        val huge = word("ВЕЕЕЕ", 0.0f, 0.0f, 0.8f, 0.3f, line = 1)
        val tall = word("Ш", 0.5f, 0.6f, 0.52f, 0.7f, line = 2)
        assertEquals(text.map { it.text }, cleaned(huge, tall))
    }

    @Test
    fun `punctuation is dropped but machine readable zone is kept`() {
        val mrz = word("<<<<<<<<<<", 0.1f, 0.9f, 0.5f, 0.92f, line = 1)
        val dash = word("—", 0.6f, 0.9f, 0.62f, 0.92f, line = 1)
        assertEquals(text.map { it.text } + mrz.text, cleaned(mrz, dash))
    }
}
