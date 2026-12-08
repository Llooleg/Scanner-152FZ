package com.example.safecopy.domain.recognition

import kotlin.math.cos
import kotlin.math.sin

/**
 * Синтетический снимок разворота паспорта: разворот уменьшен до [scale] ширины кадра, повёрнут
 * на [angleDegrees] и сдвинут на ([shiftX], [shiftY]) в физических единицах кадра. Вокруг — фон.
 */
internal class SpreadPhoto(
    val aspect: Float = 4f / 3f,
    private val scale: Double = 0.6,
    angleDegrees: Double = 4.0,
    private val shiftX: Double = 0.2,
    private val shiftY: Double = 0.25,
) {
    private val cosA = cos(Math.toRadians(angleDegrees))
    private val sinA = sin(Math.toRadians(angleDegrees))

    /** Точка разворота в долях кадра. */
    fun point(x: Float, y: Float): Pair<Float, Float> {
        val px = x.toDouble()
        val py = y.toDouble() * PassportLayout.SPREAD_ASPECT
        val qx = scale * (cosA * px - sinA * py) + shiftX
        val qy = scale * (sinA * px + cosA * py) + shiftY
        return qx.toFloat() to (qy / aspect).toFloat()
    }

    /** Слово с центром в точке разворота; ширина по числу букв, как у мелкого шрифта бланка. */
    fun word(text: String, x: Float, y: Float, line: Int, confidence: Float = 90f): OcrWord {
        val (cx, cy) = point(x, y)
        val halfW = (text.length * CHAR_WIDTH * scale / 2).toFloat()
        val halfH = (LINE_HEIGHT * scale / 2 / aspect).toFloat()
        return word(text, cx - halfW, cy - halfH, cx + halfW, cy + halfH, line, confidence = confidence)
    }

    /** Все подписи бланка на своих местах. */
    fun anchors(only: (PassportLayout.Anchor) -> Boolean = { true }): List<OcrWord> =
        PassportLayout.ANCHORS.filter(only).mapIndexed { i, a -> word(a.word.lowercase(), a.x, a.y, line = 100 + i) }

    /** Рамка образа прямоугольника разворота. */
    fun rect(r: NormRect): NormRect {
        val corners = listOf(point(r.left, r.top), point(r.right, r.top), point(r.left, r.bottom), point(r.right, r.bottom))
        return NormRect(corners.minOf { it.first }, corners.minOf { it.second }, corners.maxOf { it.first }, corners.maxOf { it.second })
    }

    private companion object {
        const val CHAR_WIDTH = 0.0065
        const val LINE_HEIGHT = 0.012
    }
}
