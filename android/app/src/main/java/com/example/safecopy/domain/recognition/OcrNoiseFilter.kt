package com.example.safecopy.domain.recognition

/**
 * Отсев мусора распознавания. На защитной сетке бланка и на фоне вокруг документа Tesseract «находит»
 * слова с низкой уверенностью и огромными рамками. Такое слово, попав в шаблон поля, раздувало маску
 * на полстраницы. Отсеянные слова не участвуют ни в поиске полей, ни в привязке шаблона.
 */
object OcrNoiseFilter {

    /** Уверенность Tesseract (0–100), ниже которой слово считается шумом. */
    const val MIN_CONFIDENCE = 30f

    /** Слово не может занимать больше этой доли страницы. */
    const val MAX_WORD_AREA = 0.04f

    /** Слово выше медианы надёжных слов во столько раз — не строка текста. */
    const val MAX_HEIGHT_FACTOR = 3f

    private const val RELIABLE_CONFIDENCE = 60f
    private const val MIN_RELIABLE_WORDS = 3

    fun clean(page: PageText): PageText {
        val meaningful = page.words.filter { word ->
            word.text.any { it.isLetterOrDigit() || it == '<' } &&
                word.confidence >= MIN_CONFIDENCE &&
                word.box.area <= MAX_WORD_AREA
        }
        val heights = meaningful.filter { it.confidence >= RELIABLE_CONFIDENCE }.map { it.box.height }.sorted()
        if (heights.size < MIN_RELIABLE_WORDS) return page.copy(words = meaningful)
        val limit = heights[heights.size / 2] * MAX_HEIGHT_FACTOR
        return page.copy(words = meaningful.filter { it.box.height <= limit })
    }
}
