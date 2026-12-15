package com.example.safecopy.domain.watermark

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test
    fun uniqueCodeRetriesJournalCollisions() = runTest {
        var checks = 0
        val code = generator.nextUnique {
            checks++
            checks < 3
        }

        assertEquals(3, checks)
        assertTrue(Regex("SC-[0-9A-F]{4}").matches(code))
    }

    @Test
    fun uniqueCodeDoesNotReuseCodeReservedInThisProcess() = runTest {
        val first = generator.nextUnique { false }
        val second = generator.nextUnique { candidate -> candidate == first }

        assertNotEquals(first, second)
    }

    @Test(expected = IllegalStateException::class)
    fun uniqueCodeFailsAfterTooManyCollisions() = runTest {
        generator.nextUnique { true }
    }
}
