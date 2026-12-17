package com.example.safecopy.processing.recognition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.safecopy.domain.model.DocumentType
import com.example.safecopy.domain.recognition.FieldKind
import com.example.safecopy.domain.recognition.FieldLocator
import com.example.safecopy.domain.recognition.MaskComposer
import com.example.safecopy.domain.recognition.MaskSettings
import com.example.safecopy.domain.recognition.NumberMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SnilsRecognitionInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val recognizer = DocumentRecognizer(TesseractTextRecognizer(TessDataInstaller(context)))

    @Test
    fun adi7OnBackgroundMasksNumberAndPlaceWithoutCoveringHeadingOrName() = runBlocking {
        verifyAdi7(placeLeftOfDate = false)
    }

    @Test
    fun adi7WithBirthplaceLeftOfDateMasksOnlyThePlace() = runBlocking {
        verifyAdi7(placeLeftOfDate = true)
    }

    private suspend fun verifyAdi7(placeLeftOfDate: Boolean) {
        val sample = Specimen(1340, 920)
        sample.canvas.drawRect(210f, 230f, 1170f, 795f, Paint().apply { color = Color.rgb(218, 237, 208) })
        val heading = sample.text("СТРАХОВОЕ СВИДЕТЕЛЬСТВО", 345, 315)
        sample.text("ОБЯЗАТЕЛЬНОГО ПЕНСИОННОГО СТРАХОВАНИЯ", 275, 360)
        val number = sample.text("123-456-789 00", 495, 415)
        sample.text("Ф.И.О.     ТЕСТОВА", 250, 475)
        val name = sample.text("ПРИМЕРОВНА", 470, 560)
        sample.text("Дата и место рождения", 250, 625)
        val date = sample.text("08 июня 1956", if (placeLeftOfDate) 825 else 720, if (placeLeftOfDate) 673 else 625)
        val place = sample.text("ГОРОД ПРИМЕР", 470, 673)
        if (placeLeftOfDate) sample.text("ЖЕНСКИЙ", 470, 735)
        else sample.text("Пол                    ЖЕНСКИЙ", 250, 735)

        verify(sample, 0, listOf(number, place), listOf(heading, name, date))
    }

    @Test
    fun adiRegWithRotationAndDownscalingRendersAtOriginalResolution() = runBlocking {
        val sample = Specimen(1480, 2060)
        val heading = sample.text("Уведомление о регистрации (АДИ-РЕГ)", 195, 335)
        sample.text("Страховой номер (СНИЛС)", 195, 450)
        val number = sample.text("123-456-789 00", 780, 450)
        sample.text("Фамилия", 195, 505)
        sample.text("ТЕСТОВ", 780, 505)
        sample.text("Имя", 195, 560)
        sample.text("ПРИМЕР", 780, 560)
        sample.text("Отчество", 195, 615)
        val name = sample.text("ПРИМЕРОВИЧ", 780, 615)
        sample.text("Дата рождения", 195, 670)
        val date = sample.text("08.06.1956", 780, 670)
        sample.text("Место рождения", 195, 725)
        val place = sample.text("ГОРОД ПРИМЕР", 780, 725)
        sample.text("Пол", 195, 780)
        sample.text("МУЖСКОЙ", 780, 780)

        verify(sample, 90, listOf(number, place), listOf(heading, name, date))
    }

    private suspend fun verify(sample: Specimen, turn: Int, hidden: List<Rect>, visible: List<Rect>) {
        val input = sample.bitmap.rotatedCopy(turn)
        val recognition = recognizer.recognize(listOf(input))
        val ocr = recognition.pages.single()
        assertEquals(ocr.text, DocumentType.SNILS, recognition.detectedType)
        assertEquals((360 - turn) % 360, ocr.rotationDegrees)
        val located = FieldLocator.locate(DocumentType.SNILS, recognition.pages).single()
        val diagnostics = ocr.words.joinToString("\n") { "${it.text} строка=${it.line} уверенность=${it.confidence} рамка=${it.box}" }
        assertTrue("Пропущены ${located.missingFields}. OCR:\n$diagnostics", located.missingFields.isEmpty())
        val settings = MaskSettings(setOf(FieldKind.NUMBER, FieldKind.BIRTHPLACE), NumberMode.FULL)
        val mask = MaskComposer.compose(located, settings, emptyList())
        val rendered = MaskRenderer.render(input.rotatedCopy(ocr.rotationDegrees), mask.rects)
        try {
            assertEquals(sample.bitmap.width to sample.bitmap.height, rendered.width to rendered.height)
            for (bounds in hidden) {
                var ink = 0
                var covered = 0
                for (y in bounds.top until bounds.bottom) for (x in bounds.left until bounds.right) {
                    if (sample.bitmap.getPixel(x, y) != INK) continue
                    ink++
                    if (rendered.getPixel(x, y) == Color.BLACK) covered++
                }
                assertTrue("Закрыто $covered из $ink пикселей поля", ink > 0 && covered >= ink * 0.98)
            }
            for (bounds in visible) {
                for (y in bounds.top until bounds.bottom) for (x in bounds.left until bounds.right) {
                    assertEquals(sample.bitmap.getPixel(x, y), rendered.getPixel(x, y))
                }
            }
        } finally {
            rendered.recycle()
        }
    }

    private class Specimen(width: Int, height: Int) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val canvas = Canvas(bitmap)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 34f
        }

        fun text(text: String, x: Int, baseline: Int): Rect {
            canvas.drawText(text, x.toFloat(), baseline.toFloat(), paint)
            return Rect().apply {
                paint.getTextBounds(text, 0, text.length, this)
                offset(x, baseline)
            }
        }
    }

    private companion object {
        val INK = Color.rgb(28, 41, 65)
    }
}
