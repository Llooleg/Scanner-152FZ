package com.example.safecopy.domain.recognition

import com.example.safecopy.domain.model.DocumentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnilsFieldLocatorTest {
    @Test
    fun numberFollowsOcrAtDifferentPositionsAndScales() {
        for ((x, y, scale) in listOf(Triple(0.08f, 0.33f, 1f), Triple(0.51f, 0.70f, 0.55f))) {
            val heading = word("СВИДЕТЕЛЬСТВО", x, y - 0.10f, x + 0.30f * scale, y - 0.05f, 0)
            val digits = line("12 3 – 456-7 89 00", x, y, 0.021f * scale, 0.04f * scale, 1)
            // Первые цифры попали в отдельный блок Tesseract, но остались в той же физической строке.
            val split = digits.mapIndexed { i, token -> token.copy(line = if (i < 2) 2 else token.line) }
            val located = locate(PageText(0, 0.70f, listOf(heading) + split))
            val number = located.fields.getValue(FieldKind.NUMBER).numbers.single()

            assertTrue(digits.all { it.box.fractionInside(number.area) > 0.99 })
            assertFalse(number.area.intersects(heading.box))
            assertEquals(digits[4].box.left, checkNotNull(number.lastDigits).left, 1e-5f)
            assertEquals(setOf(FieldKind.BIRTHPLACE), located.missingFields)
        }
    }

    @Test
    fun adi7MasksPlaceBelowCombinedLabelAndLeavesDateAndName() {
        val name = line("ТЕСТОВНА", 0.3f, 0.42f, 0.02f, 0.035f, 0)
        val label = line("Дата и место рождения", 0.12f, 0.50f, 0.014f, 0.025f, 1)
        val date = line("08 июня 1956", 0.55f, 0.50f, 0.017f, 0.03f, 2)
        val place = line("ГОР. ТЕСТОВЫЙ", 0.30f, 0.55f, 0.02f, 0.03f, 3) +
            line("ОБЛАСТЬ", 0.30f, 0.61f, 0.02f, 0.03f, 4)
        val gender = line("Пол ЖЕНСКИЙ", 0.12f, 0.68f, 0.02f, 0.03f, 5)
        val areas = locate(page(0.65f, name, label, date, place, gender))
            .fields.getValue(FieldKind.BIRTHPLACE).areas

        assertTrue(place.all { word -> areas.any { word.box.fractionInside(it) > 0.99 } })
        assertFalse((name + label + date + gender).any { word -> areas.any { it.intersects(word.box) } })
    }

    @Test
    fun adi7MasksPlaceToTheLeftOfDateWhenGenderLabelIsMissing() {
        val name = line("ТЕСТОВНА", 0.30f, 0.42f, 0.02f, 0.03f, 0)
        val label = line("Дата и место рождения", 0.12f, 0.50f, 0.014f, 0.025f, 1)
            .mapIndexed { index, token -> token.copy(confidence = 25f, line = if (index < 3) 0 else 1) }
        val place = line("ГОРОД ПРИМЕР", 0.26f, 0.55f, 0.02f, 0.03f, 2)
        val date = line("08 июня 1956 г.", 0.62f, 0.555f, 0.02f, 0.03f, 3)
            .mapIndexed { index, token -> token.copy(line = 3 + index) }
        val gender = line("ЖЕНСКИЙ", 0.30f, 0.64f, 0.02f, 0.03f, 7)
        val located = locate(page(0.65f, name, label, place, date, gender))
        val areas = located.fields.getValue(FieldKind.BIRTHPLACE).areas

        assertTrue(place.all { word -> areas.any { word.box.fractionInside(it) > 0.99 } })
        assertFalse((name + label + date + gender).any { word -> areas.any { it.intersects(word.box) } })
    }

    @Test
    fun adiRegUsesSeparateOcrBlocksInTheBirthplaceRow() {
        val label = line("Место POЖДЕНИЯ", 0.05f, 0.46f, 0.015f, 0.022f, 0)
        val patronymic = line("ТЕСТОВИЧ", 0.52f, 0.40f, 0.02f, 0.022f, 1)
        val place = line("ГОРОД ПРИМЕР", 0.52f, 0.465f, 0.02f, 0.022f, 2)
        val gender = line("Пол МУЖСКОЙ", 0.05f, 0.52f, 0.02f, 0.022f, 3)
        val located = locate(page(1.40f, label, patronymic, place, gender))
        val areas = located.fields.getValue(FieldKind.BIRTHPLACE).areas

        assertTrue(place.all { word -> areas.any { word.box.fractionInside(it) > 0.99 } })
        assertFalse((label + patronymic + gender).any { word -> areas.any { it.intersects(word.box) } })
        assertEquals(DocumentType.SNILS, DocumentClassifier.classify("Уведомление о регистрации АДИ-РЕГ").type)
    }

    @Test
    fun unconfirmedFieldsDoNotGenerateTemplateMasks() {
        val heading = line("СТРАХОВОЕ СВИДЕТЕЛЬСТВО", 0.1f, 0.14f, 0.02f, 0.04f, 0)
        val short = line("123-456-78", 0.2f, 0.42f, 0.02f, 0.04f, 1)
        val unrelated = line("900", 0.83f, 0.42f, 0.02f, 0.04f, 1)
        val partialLabel = line("Дата и место рождения", 0.1f, 0.59f, 0.014f, 0.03f, 2)
        val located = locate(page(0.63f, heading, short, unrelated, partialLabel))

        assertTrue(located.fields.isEmpty())
        assertEquals(setOf(FieldKind.NUMBER, FieldKind.BIRTHPLACE), located.missingFields)
    }

    @Test
    fun ambiguousNumbersAreReportedAndMissingSymbolBoxesGiveFullMask() {
        val a = word("12345678900", 0.2f, 0.3f, 0.5f, 0.33f, 0, withSymbols = false)
        val b = word("23456789000", 0.2f, 0.7f, 0.5f, 0.73f, 1)
        val ambiguous = locate(page(0.7f, listOf(a, b)))
        assertTrue(FieldKind.NUMBER in ambiguous.missingFields)

        val located = locate(page(0.7f, listOf(a)))
        assertNull(located.fields.getValue(FieldKind.NUMBER).numbers.single().lastDigits)
        val mask = MaskComposer.compose(located, MaskSettings(setOf(FieldKind.NUMBER), NumberMode.KEEP_LAST_4), emptyList())
        assertTrue(mask.numberFallback)
        assertTrue(a.box.fractionInside(mask.rects.single()) > 0.99)
    }

    private fun locate(page: PageText) = FieldLocator.locate(DocumentType.SNILS, listOf(page)).single()
}
