package com.example.safecopy.domain.watermark

import org.junit.Assert.assertTrue
import org.junit.Test

class CopyCodeGeneratorTest {

    private val generator = CopyCodeGenerator()

    @Test
    fun codesMatchFormatAndVary() {
        val codes = List(1000) { generator.next() }
        val format = Regex("SC-[0-9A-F]{4}")
        assertTrue(codes.all(format::matches))
        // При 65 536 вариантах ожидается около 8 совпадений на тысячу.
        assertTrue(codes.toSet().size > 900)
    }
}
