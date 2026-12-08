package com.example.safecopy.domain.recognition

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Положение разворота паспорта на снимке. Отображение подобия (масштаб, поворот, сдвиг) из долей
 * разворота в доли страницы. Работает в «физических» координатах, где по обеим осям одна единица:
 * x как есть, y умножен на отношение высоты к ширине.
 */
class SpreadPlacement internal constructor(
    private val pageAspect: Float,
    private val scaleRe: Double,
    private val scaleIm: Double,
    private val shiftX: Double,
    private val shiftY: Double,
) {
    /** Точка разворота на странице, в долях страницы. */
    fun mapPoint(x: Float, y: Float): Pair<Float, Float> {
        val px = x.toDouble()
        val py = y.toDouble() * PassportLayout.SPREAD_ASPECT
        val qx = scaleRe * px - scaleIm * py + shiftX
        val qy = scaleIm * px + scaleRe * py + shiftY
        return qx.toFloat() to (qy / pageAspect).toFloat()
    }

    /** Рамка образа прямоугольника на странице, без обрезки. */
    fun mapUnclipped(rect: NormRect): RectBounds {
        val corners = listOf(
            mapPoint(rect.left, rect.top),
            mapPoint(rect.right, rect.top),
            mapPoint(rect.left, rect.bottom),
            mapPoint(rect.right, rect.bottom),
        )
        return RectBounds(
            corners.minOf { it.first },
            corners.minOf { it.second },
            corners.maxOf { it.first },
            corners.maxOf { it.second },
        )
    }

    /**
     * Область разворота на странице, обрезанная по краям. null — если на страницу попадает меньше
     * [minVisible] её площади (например, поле второй страницы, когда снята одна).
     */
    fun map(rect: NormRect, minVisible: Float = MIN_VISIBLE): NormRect? {
        val bounds = mapUnclipped(rect)
        if (bounds.visibleFraction() < minVisible) return null
        return NormRect(
            bounds.left.coerceIn(0f, 1f),
            bounds.top.coerceIn(0f, 1f),
            bounds.right.coerceIn(0f, 1f),
            bounds.bottom.coerceIn(0f, 1f),
        )
    }

    /** Какая часть разворота снята. */
    fun role(): PageRole {
        val issue = mapUnclipped(PassportLayout.ISSUE_PAGE).visibleFraction()
        val personal = mapUnclipped(PassportLayout.PERSONAL_PAGE).visibleFraction()
        return when {
            issue >= HALF_VISIBLE && personal >= HALF_VISIBLE -> PageRole.PASSPORT_SPREAD
            issue >= personal -> PageRole.PASSPORT_ISSUE
            else -> PageRole.PASSPORT_PERSONAL
        }
    }

    /** Прямоугольник без требования left ≤ right в пределах страницы: образ может выходить за край. */
    class RectBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun visibleFraction(): Float {
            val area = (right - left) * (bottom - top)
            if (area <= 0f) return 0f
            val w = min(right, 1f) - max(left, 0f)
            val h = min(bottom, 1f) - max(top, 0f)
            return if (w <= 0f || h <= 0f) 0f else w * h / area
        }
    }

    private companion object {
        const val MIN_VISIBLE = 0.4f
        const val HALF_VISIBLE = 0.6f
    }
}

/**
 * Находит разворот паспорта на снимке по напечатанным подписям бланка («Фамилия», «Код подразделения»…).
 * Так шаблоны полей ложатся на бланк, даже если в кадр попал фон или страница обрезана неточно.
 * Подписи, распознанные не на своём месте, отбрасываются по невязке.
 */
object PassportAligner {

    /** Минимум разных подписей бланка, по которым положение считается надёжным. */
    const val MIN_ANCHORS = 3

    /** Допустимая невязка подписи, в долях ширины разворота. */
    private const val MAX_RESIDUAL = 0.03

    /** Ширина разворота на странице, в ширинах страницы. */
    private const val MIN_SCALE = 0.2
    private const val MAX_SCALE = 1.6

    /** OCR уже выбрал поворот, при котором текст горизонтален; остаётся только небольшой наклон. */
    private const val MAX_ANGLE_DEGREES = 20.0

    private class Pair2(val label: String, val px: Double, val py: Double, val qx: Double, val qy: Double)

    fun align(page: PageText): SpreadPlacement? {
        var pairs = matchAnchors(page)
        while (pairs.map { it.label }.distinct().size >= MIN_ANCHORS) {
            val fit = fit(pairs)
            val scale = hypot(fit[0], fit[1])
            if (scale <= 0.0) return null
            val residuals = pairs.map { residual(fit, it) / scale }
            val worst = residuals.indices.maxBy { residuals[it] }
            if (residuals[worst] <= MAX_RESIDUAL) {
                val angle = Math.toDegrees(atan2(fit[1], fit[0]))
                if (scale !in MIN_SCALE..MAX_SCALE || abs(angle) > MAX_ANGLE_DEGREES) return null
                return SpreadPlacement(page.aspect, fit[0], fit[1], fit[2], fit[3])
            }
            pairs = pairs.filterIndexed { i, _ -> i != worst }
        }
        return null
    }

    /** Подписи, каждая из которых нашлась на странице ровно один раз. */
    private fun matchAnchors(page: PageText): List<Pair2> {
        val words = page.words.map { NormalizedText.normalizeWord(it.text) to it.box }
        return PassportLayout.ANCHORS.mapNotNull { anchor ->
            val found = words.filter { (text, _) -> similar(text, anchor.word) }
            val box = found.singleOrNull()?.second ?: return@mapNotNull null
            Pair2(
                anchor.label,
                anchor.x.toDouble(),
                anchor.y.toDouble() * PassportLayout.SPREAD_ASPECT,
                box.centerX.toDouble(),
                box.centerY.toDouble() * page.aspect,
            )
        }
    }

    /** Короткие подписи («Имя», «Пол») — только точно, длинные — с одной ошибкой OCR. */
    private fun similar(text: String, anchor: String): Boolean {
        if (anchor.length < 5) return text == anchor
        if (abs(text.length - anchor.length) > 1) return false
        return NormalizedText.levenshtein(text, anchor, 1) <= 1
    }

    /** Подобие методом наименьших квадратов: q = a·p + b, где a = scaleRe + i·scaleIm. */
    private fun fit(pairs: List<Pair2>): DoubleArray {
        val n = pairs.size
        val pcx = pairs.sumOf { it.px } / n
        val pcy = pairs.sumOf { it.py } / n
        val qcx = pairs.sumOf { it.qx } / n
        val qcy = pairs.sumOf { it.qy } / n
        var re = 0.0
        var im = 0.0
        var norm = 0.0
        for (p in pairs) {
            val dx = p.px - pcx
            val dy = p.py - pcy
            val ex = p.qx - qcx
            val ey = p.qy - qcy
            // (e) · conj(d)
            re += ex * dx + ey * dy
            im += ey * dx - ex * dy
            norm += dx * dx + dy * dy
        }
        if (norm == 0.0) return doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        val a = re / norm
        val b = im / norm
        return doubleArrayOf(a, b, qcx - (a * pcx - b * pcy), qcy - (b * pcx + a * pcy))
    }

    private fun residual(fit: DoubleArray, p: Pair2): Double {
        val x = fit[0] * p.px - fit[1] * p.py + fit[2]
        val y = fit[1] * p.px + fit[0] * p.py + fit[3]
        return hypot(x - p.qx, y - p.qy)
    }
}
