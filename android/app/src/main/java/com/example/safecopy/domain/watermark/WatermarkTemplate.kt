package com.example.safecopy.domain.watermark

/** Однострочный шаблон с четырьмя обязательными подстановками. */
class WatermarkTemplate private constructor(val pattern: String) {
    fun render(details: WatermarkDetails): String {
        val values = mapOf(
            RECIPIENT to details.recipient,
            PURPOSE to details.purpose,
            DATE to details.formattedDate,
            CODE to details.code,
        ).mapValues { (_, value) -> value.trim().replace(WHITESPACE, " ") }

        // В превью пропускаем пустые части, чтобы сохранить вид шаблона по умолчанию.
        return pattern.split(SEPARATOR)
            .map { part -> PLACEHOLDER.replace(part) { values.getValue(it.value) }.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(SEPARATOR)
    }

    companion object {
        const val MAX_LENGTH = 100

        private const val RECIPIENT = "{получатель}"
        private const val PURPOSE = "{цель}"
        private const val DATE = "{дата}"
        private const val CODE = "{код}"
        private const val SEPARATOR = " · "
        private val REQUIRED_FIELDS = setOf(RECIPIENT, PURPOSE, DATE, CODE)
        private val PLACEHOLDER = Regex("\\{[^{}]+\\}")
        private val WHITESPACE = Regex("\\s+")

        val DEFAULT = WatermarkTemplate("КОПИЯ$SEPARATOR$RECIPIENT$SEPARATOR$PURPOSE$SEPARATOR$DATE$SEPARATOR$CODE")

        fun parse(input: String): WatermarkTemplate? {
            if (input.length > MAX_LENGTH || input.any { it.isISOControl() || it == '\u2028' || it == '\u2029' }) {
                return null
            }
            val pattern = input.trim()
            val fields = PLACEHOLDER.findAll(pattern).map { it.value }.toList()
            if (fields.size != REQUIRED_FIELDS.size || fields.toSet() != REQUIRED_FIELDS) return null
            if (PLACEHOLDER.replace(pattern, "").any { it == '{' || it == '}' }) return null
            return WatermarkTemplate(pattern)
        }
    }
}
