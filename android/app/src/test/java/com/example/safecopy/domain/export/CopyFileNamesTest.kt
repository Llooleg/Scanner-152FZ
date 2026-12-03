package com.example.safecopy.domain.export

import com.example.safecopy.domain.model.DocumentType
import org.junit.Assert.assertEquals
import org.junit.Test

class CopyFileNamesTest {

    @Test
    fun pdfIsAlwaysSingleFile() {
        assertEquals(
            listOf("passport_copy_SC-7F3A.pdf"),
            CopyFileNames.create(DocumentType.PASSPORT_RF, "SC-7F3A", ExportFormat.PDF, pageCount = 3),
        )
    }

    @Test
    fun jpegPagesAreNumberedOnlyWhenSeveral() {
        assertEquals(
            listOf("snils_copy_SC-0001.jpg"),
            CopyFileNames.create(DocumentType.SNILS, "SC-0001", ExportFormat.JPEG, pageCount = 1),
        )
        assertEquals(
            listOf("inn_copy_SC-0001_1.jpg", "inn_copy_SC-0001_2.jpg"),
            CopyFileNames.create(DocumentType.INN, "SC-0001", ExportFormat.JPEG, pageCount = 2),
        )
    }
}
