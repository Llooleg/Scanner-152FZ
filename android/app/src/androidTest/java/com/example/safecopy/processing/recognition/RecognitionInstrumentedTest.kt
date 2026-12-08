package com.example.safecopy.processing.recognition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.safecopy.domain.model.DocumentType
import com.example.safecopy.domain.recognition.FieldKind
import com.example.safecopy.domain.recognition.FieldLocator
import com.example.safecopy.domain.recognition.FieldPlacement
import com.example.safecopy.domain.recognition.MaskComposer
import com.example.safecopy.domain.recognition.MaskSettings
import com.example.safecopy.domain.recognition.NormRect
import com.example.safecopy.domain.recognition.NumberLayout
import com.example.safecopy.domain.recognition.NumberMode
import com.example.safecopy.domain.recognition.PassportLayout
import com.example.safecopy.domain.recognition.PageRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Настоящий Tesseract на синтетическом развороте паспорта, нарисованном в тесте (вымышленные данные).
 * Проверяет распознавание типа, выпрямление повёрнутой страницы, поиск последних цифр на вертикальной
 * полосе и то, что маска действительно впечатывается в пиксели.
 */
@RunWith(AndroidJUnit4::class)
class RecognitionInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val textRecognizer = TesseractTextRecognizer(TessDataInstaller(context))
    private val recognizer = DocumentRecognizer(textRecognizer)
    private val stripReader = NumberStripReader(textRecognizer)

    private val specimen = Specimen.draw()

    @Test
    fun specimenIsRecognizedAsPassport() = runBlocking {
        val recognition = recognizer.recognize(listOf(specimen.bitmap))
        assertEquals(DocumentType.PASSPORT_RF, recognition.detectedType)
        assertEquals(0, recognition.pages.single().rotationDegrees)
    }

    @Test
    fun turnedPagesAreStraightened() = runBlocking {
        // Страницу повернули на N° по часовой — выпрямляется поворотом на (360 − N)°.
        for (turn in listOf(90, 180, 270)) {
            val recognition = recognizer.recognize(listOf(specimen.bitmap.rotatedCopy(turn)))
            assertEquals("поворот $turn", DocumentType.PASSPORT_RF, recognition.detectedType)
            assertEquals("поворот $turn", (360 - turn) % 360, recognition.pages.single().rotationDegrees)
        }
    }

    @Test
    fun lastFourDigitsAreFoundOnVerticalStrip() = runBlocking {
        val strip = PassportLayout.UPPER_FIELDS.single { it.numberLayout == NumberLayout.VERTICAL_STRIP }.area
        val digits = stripReader.findLastDigits(specimen.bitmap, strip)
        assertNotNull("Последние цифры не найдены", digits)
        val hole = digits!!
        assertTrue("Рамка вне полосы: $hole", hole.fractionInside(strip.expanded(0.01f, 0.01f)) > 0.99f)
        // Рамка — над «3456», а не над серией «45 06».
        assertTrue("Рамка не на последних цифрах: $hole", hole.centerY in specimen.lastDigitsY)
        assertTrue("Рамка задевает серию: $hole", hole.bottom < specimen.seriesY.start)
    }

    @Test
    fun fullPipelineMasksPixels() = runBlocking {
        val recognition = recognizer.recognize(listOf(specimen.bitmap))
        var located = FieldLocator.locate(DocumentType.PASSPORT_RF, recognition.pages).single()
        assertEquals(PageRole.PASSPORT_SPREAD, located.role)
        assertEquals("Разворот не привязан по подписям", FieldPlacement.ALIGNED, located.placement)
        val found = located.fields.getValue(FieldKind.NUMBER).numbers
            .filter { it.layout == NumberLayout.VERTICAL_STRIP }
            .associate { it.area to stripReader.findLastDigits(specimen.bitmap, it.area) }
        located = located.mapNumbers { n -> if (n.layout == NumberLayout.VERTICAL_STRIP) n.copy(lastDigits = found[n.area]) else n }

        val settings = MaskSettings(
            hidden = setOf(FieldKind.NUMBER, FieldKind.DIVISION_CODE, FieldKind.BIRTHPLACE),
            numberMode = NumberMode.KEEP_LAST_4,
        )
        val mask = MaskComposer.compose(located, settings, emptyList())
        val out = MaskRenderer.render(specimen.bitmap, mask.rects)

        assertTrue("Код подразделения виден", isBlack(out, specimen.divisionCode))
        assertTrue("Место рождения видно", isBlack(out, specimen.birthplace))
        assertTrue("Серия видна", isBlack(out, specimen.series))
        assertTrue("Машиночитаемая зона видна", isBlack(out, specimen.mrz))
        assertTrue("Последние 4 цифры закрашены, хотя должны остаться", !isBlack(out, specimen.lastDigits))
        assertTrue("Фото закрашено, хотя по настройкам видно", !isBlack(out, specimen.photo))
        assertTrue("Фамилия закрашена, хотя её скрывать не просили", !isAnyBlack(out, specimen.surname))
    }

    @Test
    fun rendererFillsSolidBlackAndKeepsTheRest() {
        val page = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val out = MaskRenderer.render(page, listOf(NormRect(0.25f, 0.25f, 0.5f, 0.5f)))
        assertEquals(Color.BLACK, out.getPixel(60, 30))
        assertEquals(Color.WHITE, out.getPixel(150, 80))
        assertEquals("Оригинал не должен меняться", Color.WHITE, page.getPixel(60, 30))
    }

    /** Хоть один пиксель области чёрный. */
    private fun isAnyBlack(bitmap: Bitmap, area: NormRect): Boolean {
        for (y in (area.top * bitmap.height).toInt() until (area.bottom * bitmap.height).toInt()) {
            for (x in (area.left * bitmap.width).toInt() until (area.right * bitmap.width).toInt()) {
                if (bitmap.getPixel(x, y) == Color.BLACK) return true
            }
        }
        return false
    }

    /** Все пиксели в центральной части области чёрные. */
    private fun isBlack(bitmap: Bitmap, area: NormRect): Boolean {
        val inner = NormRect(
            area.left + area.width * 0.2f, area.top + area.height * 0.2f,
            area.right - area.width * 0.2f, area.bottom - area.height * 0.2f,
        )
        for (y in (inner.top * bitmap.height).toInt() until (inner.bottom * bitmap.height).toInt()) {
            for (x in (inner.left * bitmap.width).toInt() until (inner.right * bitmap.width).toInt()) {
                if (bitmap.getPixel(x, y) != Color.BLACK) return false
            }
        }
        return true
    }

    /**
     * Синтетический разворот стр. 2–3 (вымышленные данные). Подписи бланка стоят там же, где на настоящем
     * бланке (PassportLayout), значения — на своих строках. Координаты нарисованного — в долях страницы.
     */
    private class Specimen(
        val bitmap: Bitmap,
        val divisionCode: NormRect,
        val birthplace: NormRect,
        val surname: NormRect,
        val photo: NormRect,
        val series: NormRect,
        val lastDigits: NormRect,
        val mrz: NormRect,
        val seriesY: ClosedFloatingPointRange<Float>,
        val lastDigitsY: ClosedFloatingPointRange<Float>,
    ) {
        companion object {
            private const val W = 1250
            private const val H = 1760

            fun draw(): Specimen {
                val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                val canvas = Canvas(bitmap)
                val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(110, 60, 60); textSize = 24f }
                val value = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 34f }

                /** Текст с левым краем [x] и серединой строки [cy] (доли страницы); возвращает его рамку. */
                fun text(s: String, x: Float, cy: Float, paint: Paint): NormRect {
                    val baseline = cy * H + paint.textSize * 0.35f
                    canvas.drawText(s, x * W, baseline, paint)
                    return NormRect(x, (baseline - paint.textSize) / H, x + paint.measureText(s) / W, (baseline + 8) / H)
                }

                /** Подпись бланка, центр которой — в точке подписи из PassportLayout. */
                fun labelAt(word: String) {
                    val anchor = PassportLayout.ANCHORS.first { it.word == word.uppercase() }
                    text(word, anchor.x - label.measureText(word) / W / 2, anchor.y, label)
                }

                text("РОССИЙСКАЯ ФЕДЕРАЦИЯ", 0.30f, 0.068f, value)
                labelAt("Паспорт"); labelAt("выдан")
                text("ОТДЕЛОМ УФМС РОССИИ", 0.22f, 0.122f, value)
                text("ПО ГОР. МОСКВЕ В РАЙОНЕ ТЕСТОВОМ", 0.08f, 0.160f, value)
                text("Дата", 0.080f, 0.237f, label); labelAt("выдачи")
                text("01.02.2015", 0.20f, 0.230f, value)
                text("Код", 0.396f, 0.239f, label); labelAt("подразделения")
                val code = text("770-001", 0.62f, 0.230f, value)
                labelAt("Личный"); text("код", 0.727f, 0.325f, label)
                labelAt("Личная"); labelAt("подпись")

                val photoPx = android.graphics.RectF(0.04f * W, 0.60f * H, 0.33f * W, 0.855f * H)
                canvas.drawRect(photoPx, Paint().apply { color = Color.rgb(150, 150, 150) })
                labelAt("Фамилия")
                val surname = text("ИВАНОВ", 0.55f, 0.590f, value)
                labelAt("Имя"); text("ИВАН", 0.55f, 0.650f, value)
                labelAt("Отчество"); text("ИВАНОВИЧ", 0.55f, 0.690f, value)
                labelAt("Пол"); text("МУЖ.", 0.40f, 0.728f, value)
                text("Дата", 0.494f, 0.722f, label); text("рождения", 0.494f, 0.735f, label)
                text("01.01.1990", 0.60f, 0.730f, value)
                labelAt("Место"); text("рождения", 0.342f, 0.768f, label)
                val birth = text("ГОР. МОСКВА", 0.45f, 0.770f, value)

                val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 30f; typeface = Typeface.MONOSPACE }
                val mrzText = "PNRUSIVANOV<<IVAN<IVANOVICH<<<<<<<<<<<<<<<"
                val mrz = text(mrzText, 0.03f, 0.93f, mono)

                // Серия и номер красным вертикально вдоль правого края стр. 2, читается снизу вверх.
                val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 30, 30); textSize = 44f }
                val number = "45 06 123456"
                val baseX = 1200f
                val startY = 700f
                canvas.save()
                canvas.rotate(-90f, baseX, startY)
                canvas.drawText(number, baseX, startY, red)
                canvas.restore()
                val total = red.measureText(number)
                val seriesLen = red.measureText("45 06")
                val prefixLen = red.measureText("45 06 12")
                val stripX = NormRect((baseX - red.textSize) / W, 0f, (baseX + 8) / W, 1f)
                val series = NormRect(stripX.left, (startY - seriesLen) / H, stripX.right, startY / H)
                val last = NormRect(stripX.left, (startY - total) / H, stripX.right, (startY - prefixLen) / H)

                return Specimen(
                    bitmap = bitmap,
                    divisionCode = code,
                    birthplace = birth,
                    surname = surname,
                    photo = NormRect(photoPx.left / W, photoPx.top / H, photoPx.right / W, photoPx.bottom / H),
                    series = series,
                    lastDigits = last,
                    mrz = mrz,
                    seriesY = series.top..series.bottom,
                    lastDigitsY = last.top..last.bottom,
                )
            }
        }
    }
}
