package com.example.safecopy.data.backup

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

object BackupContainer {
    const val MAGIC = "SCBK"
    const val VERSION = 1

    data class DocumentBackup(
        val id: Long,
        val type: String,
        val pages: List<ByteArray>
    )

    fun write(documents: List<DocumentBackup>, output: OutputStream) {
        val data = DataOutputStream(output)
        data.writeBytes(MAGIC)
        data.writeByte(VERSION)
        data.writeInt(documents.size)

        for (doc in documents) {
            data.writeLong(doc.id)

            val typeBytes = doc.type.toByteArray(Charsets.UTF_8)
            data.writeInt(typeBytes.size)
            data.write(typeBytes)

            data.writeInt(doc.pages.size)
            for (page in doc.pages) {
                data.writeInt(page.size)
                data.write(page)
            }
        }
        data.flush()
    }

    fun read(input: InputStream): List<DocumentBackup> {
        val data = DataInputStream(input)
        val magic = ByteArray(4)
        data.readFully(magic)
        if (String(magic) != MAGIC) throw IllegalArgumentException("Неверный формат файла")

        val version = data.readByte()
        if (version != VERSION.toByte()) throw IllegalArgumentException("Неподдерживаемая версия: $version")

        val docCount = data.readInt()
        val documents = mutableListOf<DocumentBackup>()

        for (i in 0 until docCount) {
            val id = data.readLong()

            val typeLen = data.readInt()
            val typeBytes = ByteArray(typeLen)
            data.readFully(typeBytes)
            val type = String(typeBytes, Charsets.UTF_8)

            val pageCount = data.readInt()
            val pages = mutableListOf<ByteArray>()
            for (j in 0 until pageCount) {
                val pageSize = data.readInt()
                val pageData = ByteArray(pageSize)
                data.readFully(pageData)
                pages.add(pageData)
            }

            documents.add(DocumentBackup(id, type, pages))
        }

        return documents
    }
}
