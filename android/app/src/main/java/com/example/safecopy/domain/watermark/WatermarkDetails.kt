package com.example.safecopy.domain.watermark

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Назначение копии: кому, зачем, когда и под каким кодом она передаётся.
 * [opacityPercent] — плотность знака: в интерфейсе, как в ТЗ, подписана «Прозрачность»,
 * больший процент — заметнее знак.
 */
data class WatermarkDetails(
    val code: String,
    val date: LocalDate,
    val recipient: String = "",
    val purpose: String = "",
    val opacityPercent: Int = DEFAULT_OPACITY,
) {
    init {
        require(opacityPercent in MIN_OPACITY..MAX_OPACITY) { "Прозрачность вне диапазона: $opacityPercent" }
    }

    val isComplete: Boolean get() = recipient.isNotBlank() && purpose.isNotBlank()

    val formattedDate: String get() = date.format(DATE_FORMAT)

    /** Текст, который повторяется по всей странице. Незаполненные поля пропускаются (для превью). */
    val text: String
        get() = listOf(PREFIX, recipient, purpose, formattedDate, code)
            .map { it.trim().replace(WHITESPACE, " ") }
            .filter { it.isNotEmpty() }
            .joinToString(SEPARATOR)

    companion object {
        const val MIN_OPACITY = 20
        const val MAX_OPACITY = 60
        const val DEFAULT_OPACITY = 40

        /** Ограничение длины получателя и цели: слишком длинный знак перестаёт помещаться на странице. */
        const val MAX_FIELD_LENGTH = 60

        private const val PREFIX = "КОПИЯ"
        private const val SEPARATOR = " · "
        private val WHITESPACE = Regex("\\s+")
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    }
}
