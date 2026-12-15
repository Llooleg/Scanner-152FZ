package com.example.safecopy.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Имя [com.example.safecopy.domain.model.DocumentType]. */
    val type: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("document_id")],
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_id") val documentId: Long = 0,
    @ColumnInfo(name = "page_index") val pageIndex: Int,
    /** Имя зашифрованного файла в каталоге страниц. */
    @ColumnInfo(name = "file_name") val fileName: String,
    val width: Int,
    val height: Int,
)

@Entity(
    tableName = "share_log",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("document_id"), Index("code")],
)
data class ShareLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_id") val documentId: Long,
    val recipient: String,
    val purpose: String,
    @ColumnInfo(name = "sent_at") val sentAt: Long,
    /** Имя [com.example.safecopy.domain.journal.ShareChannel]. */
    val channel: String,
    val code: String,
)

data class DocumentSummary(
    val id: Long,
    val type: String,
    val updatedAt: Long,
    val pageCount: Int,
    val copiesCount: Int,
)

data class ShareLogSummary(
    val id: Long,
    val documentId: Long,
    val documentType: String,
    val recipient: String,
    val purpose: String,
    val sentAt: Long,
    val channel: String,
    val code: String,
)

@Dao
abstract class DocumentDao {

    @Query(
        """
        SELECT d.id, d.type, d.updated_at AS updatedAt,
               (SELECT COUNT(*) FROM pages p WHERE p.document_id = d.id) AS pageCount,
               (SELECT COUNT(DISTINCT l.code) FROM share_log l WHERE l.document_id = d.id) AS copiesCount
        FROM documents d
        ORDER BY d.updated_at DESC, d.id DESC
        """
    )
    abstract fun observeSummaries(): Flow<List<DocumentSummary>>

    @Query("SELECT type FROM documents WHERE id = :documentId")
    abstract suspend fun type(documentId: Long): String?

    @Query("SELECT * FROM pages WHERE document_id = :documentId ORDER BY page_index")
    abstract suspend fun pages(documentId: Long): List<PageEntity>

    @Query("SELECT file_name FROM pages")
    abstract suspend fun allFileNames(): List<String>

    @Query("DELETE FROM documents WHERE id = :documentId")
    abstract suspend fun delete(documentId: Long)

    @Insert
    protected abstract suspend fun insertDocument(document: DocumentEntity): Long

    @Insert
    protected abstract suspend fun insertPages(pages: List<PageEntity>)

    @Transaction
    open suspend fun insertWithPages(document: DocumentEntity, pages: List<PageEntity>): Long {
        val id = insertDocument(document)
        insertPages(pages.map { it.copy(documentId = id) })
        return id
    }
}

@Dao
abstract class ShareLogDao {
    @Query(
        """
        SELECT l.id, l.document_id AS documentId, d.type AS documentType,
               l.recipient, l.purpose, l.sent_at AS sentAt, l.channel, l.code
        FROM share_log l
        JOIN documents d ON d.id = l.document_id
        ORDER BY l.sent_at DESC, l.id DESC
        """
    )
    abstract fun observeEntries(): Flow<List<ShareLogSummary>>

    @Query("SELECT EXISTS(SELECT 1 FROM share_log WHERE code = :code)")
    abstract suspend fun codeExists(code: String): Boolean

    @Insert
    abstract suspend fun insert(entry: ShareLogEntity)
}

@Database(
    entities = [DocumentEntity::class, PageEntity::class, ShareLogEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class SafeCopyDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun shareLogDao(): ShareLogDao

    companion object {
        const val NAME = "safecopy.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `share_log` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `document_id` INTEGER NOT NULL,
                        `recipient` TEXT NOT NULL,
                        `purpose` TEXT NOT NULL,
                        `sent_at` INTEGER NOT NULL,
                        `channel` TEXT NOT NULL,
                        `code` TEXT NOT NULL,
                        FOREIGN KEY(`document_id`) REFERENCES `documents`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_log_document_id` ON `share_log` (`document_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_log_code` ON `share_log` (`code`)")
            }
        }
    }
}
