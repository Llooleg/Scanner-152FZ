package com.example.safecopy.domain.recognition

/**
 * Разметка разворота паспорта РФ (стр. 2–3) в долях разворота: x — от левого края, y — от верхнего.
 * Снята с пустого бланка (Wikimedia Commons, «Internal pass rus data page blank.jpg»). Значения полей
 * печатаются чуть выше линий бланка, поэтому области заданы с запасом.
 */
object PassportLayout {

    /** Высота разворота к ширине: 176 × 125 мм. */
    const val SPREAD_ASPECT = 1.408f

    /**
     * Слово подписи бланка и центр его рамки. Слова, которые встречаются на развороте дважды, не берутся.
     * [label] — подпись целиком: соседние слова одной подписи почти совпадают по положению и считаются за одну.
     */
    class Anchor(val word: String, val x: Float, val y: Float, val label: String = word)

    val ANCHORS = listOf(
        // Стр. 2
        Anchor("ПАСПОРТ", 0.119f, 0.127f, label = "ПАСПОРТ ВЫДАН"),
        Anchor("ВЫДАН", 0.178f, 0.127f, label = "ПАСПОРТ ВЫДАН"),
        Anchor("ВЫДАЧИ", 0.146f, 0.237f),
        Anchor("ПОДРАЗДЕЛЕНИЯ", 0.485f, 0.239f),
        Anchor("ЛИЧНЫЙ", 0.700f, 0.325f),
        Anchor("ЛИЧНАЯ", 0.687f, 0.400f, label = "ЛИЧНАЯ ПОДПИСЬ"),
        Anchor("ПОДПИСЬ", 0.752f, 0.400f, label = "ЛИЧНАЯ ПОДПИСЬ"),
        // Стр. 3
        Anchor("ФАМИЛИЯ", 0.373f, 0.579f),
        Anchor("ИМЯ", 0.357f, 0.653f),
        Anchor("ОТЧЕСТВО", 0.372f, 0.692f),
        Anchor("ПОЛ", 0.353f, 0.730f),
        Anchor("МЕСТО", 0.364f, 0.755f),
    )

    /** Граница страниц 2 и 3 на развороте. */
    const val SEAM = 0.5f

    val ISSUE_PAGE = NormRect(0f, 0f, 1f, SEAM)
    val PERSONAL_PAGE = NormRect(0f, SEAM, 1f, 1f)

    val UPPER_FIELDS = listOf(
        // Значение справа от подписи «Код подразделения».
        FieldTemplate(FieldKind.DIVISION_CODE, NormRect(0.54f, 0.205f, 0.93f, 0.258f)),
        // Тот же код выбит внизу печати.
        FieldTemplate(FieldKind.DIVISION_CODE, NormRect(0.40f, 0.355f, 0.62f, 0.43f)),
        FieldTemplate(FieldKind.NUMBER, NormRect(0.90f, 0.02f, 1.00f, 0.49f), NumberLayout.VERTICAL_STRIP),
    )

    val LOWER_FIELDS = listOf(
        FieldTemplate(FieldKind.PHOTO, NormRect(0.01f, 0.585f, 0.335f, 0.865f)),
        // Подпись «Место рождения» и три строки значения; строка «Пол / Дата рождения» выше остаётся открытой.
        FieldTemplate(FieldKind.BIRTHPLACE, NormRect(0.335f, 0.745f, 0.93f, 0.862f)),
        FieldTemplate(FieldKind.NUMBER, NormRect(0.90f, 0.52f, 1.00f, 0.862f), NumberLayout.VERTICAL_STRIP),
        FieldTemplate(FieldKind.NUMBER, NormRect(0.00f, 0.862f, 1.00f, 1.00f), NumberLayout.MACHINE_READABLE),
        FieldTemplate(FieldKind.DIVISION_CODE, NormRect(0.00f, 0.862f, 1.00f, 1.00f), NumberLayout.MACHINE_READABLE),
    )

    val FIELDS = UPPER_FIELDS + LOWER_FIELDS
}
