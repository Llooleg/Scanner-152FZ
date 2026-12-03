package com.example.safecopy.domain.export

import com.example.safecopy.domain.model.DocumentType

enum class ExportFormat(val extension: String, val mimeType: String) {
    PDF("pdf", "application/pdf"),
    JPEG("jpg", "image/jpeg"),
}

data class ExportOptions(
    val format: ExportFormat = ExportFormat.PDF,
    val reduceResolution: Boolean = true,
)

/** Готовый файл копии в памяти. */
class ExportFile(val name: String, val mimeType: String, val bytes: ByteArray)

/** Имена вида passport_copy_SC-7F3A.pdf; у нескольких JPEG в конце номер страницы. */
object CopyFileNames {

    fun create(type: DocumentType, code: String, format: ExportFormat, pageCount: Int): List<String> {
        val base = "${type.slug}_copy_$code"
        return if (format == ExportFormat.PDF || pageCount == 1) {
            listOf("$base.${format.extension}")
        } else {
            List(pageCount) { "${base}_${it + 1}.${format.extension}" }
        }
    }

    private val DocumentType.slug: String
        get() = when (this) {
            DocumentType.PASSPORT_RF -> "passport"
            DocumentType.SNILS -> "snils"
            DocumentType.DRIVER_LICENSE -> "driver_license"
            DocumentType.INN -> "inn"
            DocumentType.OTHER -> "document"
        }
}
