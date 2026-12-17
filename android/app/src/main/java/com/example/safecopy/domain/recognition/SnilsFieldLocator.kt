package com.example.safecopy.domain.recognition

import com.example.safecopy.domain.model.DocumentType
import kotlin.math.abs

/** Поля АДИ-7 и АДИ-РЕГ в координатах OCR повёрнутого снимка. */
internal object SnilsFieldLocator {
    private const val DASH = "‐‑‒–—−-"
    private val NUMBER_WORD = Regex("[0-9 $DASH]+")
    private val NUMBER = Regex(
        "^[0-9](?: *[0-9]){2} *[$DASH]? *[0-9](?: *[0-9]){2} *[$DASH]? *[0-9](?: *[0-9]){2} *[0-9] *[0-9]$"
    )
    private val DATE = Regex(
        """(?<!\S)[0-9]{1,2}(?:\s*[./-]\s*[0-9]{1,2}\s*[./-]\s*|\s+[а-яё]+\s+)[0-9]{4}(?:\s*г\.)?(?=\s|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val GENDER_VALUES = setOf("МУЖСКОЙ", "ЖЕНСКИЙ", "МУЖ", "ЖЕН")

    fun locate(page: PageText): LocatedPage {
        val words = page.words.filter { it.box.area > 0f && it.text.isNotBlank() }
        val rows = words.groupBy { it.line }.values.map { it.sortedBy { word -> word.box.left } }
        val number = locateNumber(page, rows)
        val birthplace = locateBirthplace(page, rows, words)
        val fields = buildMap {
            if (number != null) put(FieldKind.NUMBER, LocatedField(emptyList(), listOf(number)))
            if (birthplace.isNotEmpty()) put(FieldKind.BIRTHPLACE, LocatedField(birthplace))
        }
        return LocatedPage(
            role = PageRole.SNILS,
            fields = fields,
            placement = FieldPlacement.OCR,
            missingFields = DocumentTemplates.kindsFor(DocumentType.SNILS) - fields.keys,
        )
    }

    private fun locateNumber(page: PageText, rows: List<List<OcrWord>>): NumberOccurrence? {
        val matches = rows.flatMap { row -> numberMatches(page, row) }.ifEmpty {
            // Tesseract иногда относит части одной строки к разным блокам.
            physicalRows(rows.flatten()).flatMap { row -> numberMatches(page, row) }
        }
        // На странице ожидается один номер. Несколько совпадений требуют проверки человеком.
        val match = matches.singleOrNull() ?: return null
        return NumberOccurrence(match.area, match.lastDigits, keepable = true, layout = NumberLayout.HORIZONTAL)
    }

    private fun numberMatches(page: PageText, row: List<OcrWord>): List<FieldLocator.TextLines.Match> {
        val matches = mutableListOf<FieldLocator.TextLines.Match>()
        val run = mutableListOf<OcrWord>()
        fun readRun() {
            if (run.any { it.text.any(Char::isDigit) } &&
                run.filter { it.text.any(Char::isDigit) }.all { reliable(it) }
            ) {
                val line = page.copy(words = run.map { it.copy(line = 0) })
                matches += FieldLocator.TextLines.of(line).find(NUMBER, requireSeparateLastDigits = true)
            }
            run.clear()
        }
        for (word in row) {
            if (!NUMBER_WORD.matches(word.text)) {
                readRun()
                continue
            }
            val previous = run.lastOrNull()
            if (previous != null) {
                val gap = word.box.left - previous.box.right
                val maxGap = maxOf(previous.box.height, word.box.height) * page.aspect * 2.5f
                if (!sameRow(previous.box, word.box) || gap > maxGap) readRun()
            }
            run += word
        }
        readRun()
        return matches
    }

    private data class BirthLabel(val box: NormRect, val includesDate: Boolean)

    private fun locateBirthplace(
        page: PageText,
        rows: List<List<OcrWord>>,
        words: List<OcrWord>,
    ): List<NormRect> {
        val geometryRows = physicalRows(words)
        // Части одной подписи могут относиться к разным строкам OCR, а соседние строки — к одному блоку.
        val labels = geometryRows.mapNotNull(::birthLabel).ifEmpty { rows.mapNotNull(::birthLabel) }
        val label = labels.singleOrNull() ?: return emptyList()
        val fieldRows = if (label.includesDate) geometryRows else rows
        val labelHeight = label.box.height
        val labelWidthTolerance = labelHeight * page.aspect * 2.5f
        val nextLabel = fieldRows.mapNotNull { row ->
            val anchor = labelBox(row, "пол", 0) ?: labelBox(row, "п0л", 0)
            anchor?.takeIf { it.top >= label.box.bottom && abs(it.left - label.box.left) <= labelWidthTolerance }
        }.minByOrNull { it.top }
        val next = if (label.includesDate) {
            // На карточке подпись «Пол» иногда не читается, хотя значение строки видно.
            val gender = words.filter {
                it.box.top >= label.box.bottom && it.box.left >= label.box.left - labelWidthTolerance &&
                    reliable(it) && NormalizedText.normalizeWord(it.text) in GENDER_VALUES
            }.minByOrNull { it.box.top }
            listOfNotNull(nextLabel, gender?.box).minByOrNull { it.top }
        } else {
            nextLabel
        }

        val right = words.filter {
            it.box.left >= label.box.right && sameRow(label.box, it.box)
        }.sortedBy { it.box.left }
        // В АДИ-7 дата и место образуют многострочное поле. Его конец задаёт подпись следующего поля.
        if (label.includesDate && next == null) return emptyList()
        val columnStart = label.box.left - labelWidthTolerance
        val below = if (next != null) {
            fieldRows.mapNotNull { row ->
                row.filter {
                    it.box.centerY > label.box.bottom && it.box.centerY < next.top && it.box.left >= columnStart
                }.takeIf { it.isNotEmpty() }
            }.sortedBy { it.first().box.centerY }
        } else {
            emptyList()
        }
        val values = (listOf(right) + below).filter { it.isNotEmpty() }
        val location = if (label.includesDate) withoutDate(values) else values.flatten()
        if (location.none { it.text.any(Char::isLetter) } || location.any { !reliable(it) }) return emptyList()
        // Маски отдельных слов не перекрывают промежутки между колонками и строками.
        return location.map { it.box.expanded(it.box.height * page.aspect * 0.12f, it.box.height * 0.1f) }
    }

    private fun birthLabel(row: List<OcrWord>): BirthLabel? {
        labelBox(row, "дата и место рождения", 2, allowWeakExactMatch = true)?.let {
            return BirthLabel(it, includesDate = true)
        }
        return labelBox(row, "место рождения", 1)?.let { BirthLabel(it, includesDate = false) }
    }

    private fun labelBox(
        row: List<OcrWord>,
        phrase: String,
        allowedErrors: Int,
        allowWeakExactMatch: Boolean = false,
    ): NormRect? {
        val target = NormalizedText.normalizeWord(phrase)
        val prefix = StringBuilder()
        var allReliable = true
        for ((index, word) in row.take(5).withIndex()) {
            allReliable = allReliable && reliable(word)
            if (!allReliable && !allowWeakExactMatch) return null
            prefix.append(NormalizedText.normalizeWord(word.text))
            if (prefix.length > target.length + allowedErrors) break
            val limit = if (allReliable) allowedErrors else 0
            if (NormalizedText.levenshtein(prefix.toString(), target, limit) <= limit) {
                return NormRect.unionOf(row.take(index + 1).map { it.box })
            }
        }
        return null
    }

    private fun withoutDate(rows: List<List<OcrWord>>): List<OcrWord> {
        val dates = rows.flatMapIndexed { index, row ->
            DATE.findAll(row.joinToString(" ") { it.text }).map { index to it.range }.toList()
        }
        val (dateRow, date) = dates.singleOrNull() ?: return emptyList()
        return rows.flatMapIndexed { index, row ->
            if (index != dateRow) return@flatMapIndexed row
            var start = 0
            row.filter { word ->
                val end = start + word.text.length - 1
                val outsideDate = end < date.first || start > date.last
                start = end + 2
                outsideDate
            }
        }
    }

    private fun reliable(word: OcrWord): Boolean = word.confidence >= OcrNoiseFilter.MIN_CONFIDENCE

    private fun physicalRows(words: List<OcrWord>): List<List<OcrWord>> {
        val rows = mutableListOf<MutableList<OcrWord>>()
        for (word in words.sortedBy { it.box.centerY }) {
            val row = rows.lastOrNull { sameRow(it.first().box, word.box) }
            if (row == null) rows.add(mutableListOf(word)) else row.add(word)
        }
        return rows.map { row -> row.sortedBy { it.box.left } }
    }

    private fun sameRow(a: NormRect, b: NormRect): Boolean =
        minOf(a.bottom, b.bottom) - maxOf(a.top, b.top) >= minOf(a.height, b.height) * 0.4f
}
