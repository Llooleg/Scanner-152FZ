package com.example.safecopy.domain.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PassportAlignerTest {

    private val photo = SpreadPhoto()

    private fun assertSameRect(expected: NormRect, actual: NormRect?, tolerance: Float = 0.004f) {
        assertNotNull("Область не найдена", actual)
        actual!!
        assertEquals("left", expected.left, actual.left, tolerance)
        assertEquals("top", expected.top, actual.top, tolerance)
        assertEquals("right", expected.right, actual.right, tolerance)
        assertEquals("bottom", expected.bottom, actual.bottom, tolerance)
    }

    @Test
    fun `spread on background is located by labels`() {
        val spread = PassportAligner.align(page(photo.aspect, photo.anchors()))
        assertNotNull(spread)
        val birthplace = PassportLayout.LOWER_FIELDS.first { it.kind == FieldKind.BIRTHPLACE }.area
        assertSameRect(photo.rect(birthplace), spread!!.map(birthplace))
        assertEquals(PageRole.PASSPORT_SPREAD, spread.role())
    }

    @Test
    fun `label read in the wrong place is ignored`() {
        val words = photo.anchors { it.word != "ПОЛ" } + photo.word("пол", 0.9f, 0.1f, line = 1)
        val spread = PassportAligner.align(page(photo.aspect, words))
        val code = PassportLayout.UPPER_FIELDS.first { it.kind == FieldKind.DIVISION_CODE }.area
        assertSameRect(photo.rect(code), spread?.map(code))
    }

    @Test
    fun `labels with one OCR error still count`() {
        val words = listOf(
            photo.word("Фамипия", 0.373f, 0.579f, line = 0),
            photo.word("Отчестзо", 0.372f, 0.692f, line = 1),
            photo.word("Место", 0.364f, 0.755f, line = 2),
        )
        assertNotNull(PassportAligner.align(page(photo.aspect, words)))
    }

    @Test
    fun `two labels are not enough`() {
        val words = photo.anchors { it.word == "ФАМИЛИЯ" || it.word == "МЕСТО" }
        assertNull(PassportAligner.align(page(photo.aspect, words)))
    }

    @Test
    fun `label found twice is not used`() {
        // «Место» дважды — подпись неоднозначна, остаются только две.
        val words = photo.anchors { it.word == "ФАМИЛИЯ" || it.word == "МЕСТО" || it.word == "ИМЯ" } +
            photo.word("место", 0.7f, 0.3f, line = 1)
        assertNull(PassportAligner.align(page(photo.aspect, words)))
    }

    @Test
    fun `labels scattered at random give no placement`() {
        val words = listOf(
            word("фамилия", 0.1f, 0.1f, 0.2f, 0.12f, line = 0),
            word("имя", 0.7f, 0.15f, 0.75f, 0.17f, line = 1),
            word("отчество", 0.2f, 0.8f, 0.3f, 0.82f, line = 2),
            word("место", 0.8f, 0.9f, 0.85f, 0.92f, line = 3),
        )
        assertNull(PassportAligner.align(page(photo.aspect, words)))
    }

    @Test
    fun `single page 3 shot fills the frame`() {
        // Снята только стр. 3: её ширина — ширина кадра, верхняя половина разворота выше кадра.
        val single = SpreadPhoto(aspect = 0.7f, scale = 1.0, angleDegrees = 0.0, shiftX = 0.0, shiftY = -0.5 * PassportLayout.SPREAD_ASPECT)
        val spread = PassportAligner.align(page(single.aspect, single.anchors { it.y > PassportLayout.SEAM }))
        assertNotNull(spread)
        assertEquals(PageRole.PASSPORT_PERSONAL, spread!!.role())
        val code = PassportLayout.UPPER_FIELDS.first { it.kind == FieldKind.DIVISION_CODE }.area
        assertNull("Поле стр. 2 не должно попасть на стр. 3", spread.map(code))
        val photoField = PassportLayout.LOWER_FIELDS.first { it.kind == FieldKind.PHOTO }.area
        assertSameRect(single.rect(photoField), spread.map(photoField))
    }
}
