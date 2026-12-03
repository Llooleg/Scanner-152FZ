package com.example.safecopy.domain.watermark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WatermarkDetailsTest {

    private val empty = WatermarkDetails(code = "SC-7F3A", date = LocalDate.of(2026, 9, 6))

    @Test
    fun textContainsAllParts() {
        val details = empty.copy(recipient = "ИП Петров А.А.", purpose = "Договор аренды")
        assertEquals("КОПИЯ · ИП Петров А.А. · Договор аренды · 06.09.2026 · SC-7F3A", details.text)
    }

    @Test
    fun blankPartsAreSkippedAndWhitespaceCollapsed() {
        assertEquals("КОПИЯ · 06.09.2026 · SC-7F3A", empty.copy(recipient = "  ").text)
        assertEquals("КОПИЯ · ИП Петров · 06.09.2026 · SC-7F3A", empty.copy(recipient = " ИП\n  Петров ").text)
    }

    @Test
    fun recipientAndPurposeAreRequired() {
        assertFalse(empty.isComplete)
        assertFalse(empty.copy(recipient = "А", purpose = " ").isComplete)
        assertFalse(empty.copy(recipient = " ", purpose = "Б").isComplete)
        assertTrue(empty.copy(recipient = "А", purpose = "Б").isComplete)
    }

    @Test
    fun opacityIsLimitedToSpecRange() {
        empty.copy(opacityPercent = 20)
        empty.copy(opacityPercent = 60)
        assertThrows(IllegalArgumentException::class.java) { empty.copy(opacityPercent = 19) }
        assertThrows(IllegalArgumentException::class.java) { empty.copy(opacityPercent = 61) }
    }
}
