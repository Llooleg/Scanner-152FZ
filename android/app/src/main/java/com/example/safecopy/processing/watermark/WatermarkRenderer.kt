package com.example.safecopy.processing.watermark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.safecopy.domain.watermark.WatermarkDetails
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Впечатывает водяной знак в пиксели копии страницы: текст повторяется по диагонали на всей площади.
 * Размеры зависят от ширины страницы, поэтому уменьшенное превью выглядит так же, как готовая копия.
 */
object WatermarkRenderer {

    private const val ANGLE = -30f
    private const val TEXT_WIDTH_FRACTION = 1 / 28f
    private const val ROW_STEP = 3f
    private const val GAP = "   "

    /**
     * Сдвиг соседних строк в долях длины текста. С золотым сечением строки не выстраиваются в столбцы,
     * и даже у длинного текста на странице видны все части, включая код копии.
     */
    private const val ROW_SHIFT = 0.618f

    fun render(page: Bitmap, details: WatermarkDetails): Bitmap {
        val out = page.copy(Bitmap.Config.ARGB_8888, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(details.opacityPercent * 255 / 100, 14, 107, 103)
            textSize = out.width * TEXT_WIDTH_FRACTION
        }
        val unit = details.text + GAP
        val unitWidth = paint.measureText(unit)
        val rowStep = paint.textSize * ROW_STEP

        val centerX = out.width / 2f
        val centerY = out.height / 2f
        // Страница при любом повороте лежит внутри описанной окружности — её и заполняем.
        val radius = hypot(centerX, centerY)
        val canvas = Canvas(out)
        canvas.rotate(ANGLE, centerX, centerY)
        for (row in 0..ceil(2 * radius / rowStep).toInt()) {
            var x = centerX - radius - unitWidth * (row * ROW_SHIFT % 1f)
            while (x < centerX + radius) {
                canvas.drawText(unit, x, centerY - radius + row * rowStep, paint)
                x += unitWidth
            }
        }
        return out
    }
}
