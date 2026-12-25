package com.businessdatamanager.core.data.storage

import android.database.Cursor
import java.io.File
import java.io.IOException
import net.zetetic.database.sqlcipher.SQLiteDatabase

/** Copies a closed database between plain SQLite and SQLCipher, and reads and marks the attachments in a copy. */
internal interface DatabaseCopier {
    /**
     * Writes [source] to the new file [target] and checks the copy.
     *
     * @param sourceKey the data key when [source] is encrypted; `null` = plain
     * @param targetKey the data key when [target] is to be encrypted; `null` = plain
     */
    fun copy(source: File, sourceKey: ByteArray?, target: File, targetKey: ByteArray?)

    /** Every photo and audio clip that the `common.db` copy [database] knows. */
    fun attachments(database: File, key: ByteArray?): List<StoredAttachment>

    /** Records in the copy that all attachment files are now encrypted or not. */
    fun markAttachments(database: File, key: ByteArray?, encrypted: Boolean)
}

/** With SQLCipher's `sqlcipher_export`, which copies the whole schema and every row. */
internal class SqlCipherCopier : DatabaseCopier {
    override fun copy(source: File, sourceKey: ByteArray?, target: File, targetKey: ByteArray?) =
        open(source, sourceKey) { db ->
            db.execSQL("ATTACH DATABASE ? AS copy KEY ?", arrayOf<Any>(target.path, targetKey ?: PLAIN))
            db.rawExecSQL("SELECT sqlcipher_export('copy')")
            // The export leaves out the schema version, without which Room would start from nothing.
            val version = db.long("PRAGMA main.user_version")
            db.execSQL("PRAGMA copy.user_version = $version")
            verify(db)
            db.execSQL("DETACH DATABASE copy")
        }

    override fun attachments(database: File, key: ByteArray?): List<StoredAttachment> = open(database, key) { db ->
        AttachmentKind.entries.flatMap { kind ->
            val found = mutableListOf<StoredAttachment>()
            db.query("SELECT id, owner_id, file_name, is_encrypted FROM ${kind.table}") { row ->
                found += StoredAttachment(
                    kind = kind,
                    id = row.getString(ID),
                    ownerId = row.getString(OWNER),
                    fileName = row.getString(FILE_NAME),
                    encrypted = row.getInt(IS_ENCRYPTED) != 0
                )
            }
            found
        }
    }

    override fun markAttachments(database: File, key: ByteArray?, encrypted: Boolean) = open(database, key) { db ->
        AttachmentKind.entries.forEach { kind ->
            db.execSQL("UPDATE ${kind.table} SET is_encrypted = ?", arrayOf<Any>(if (encrypted) 1 else 0))
        }
    }

    private fun verify(db: SQLiteDatabase) {
        val tables = mutableListOf<String>()
        db.query("SELECT name FROM main.sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'") {
            tables += it.getString(0)
        }
        val complete = tables.all { table ->
            db.long("SELECT COUNT(*) FROM main.`$table`") == db.long("SELECT COUNT(*) FROM copy.`$table`")
        }
        if (!complete) throw IOException("incomplete copy")
        db.query("PRAGMA copy.quick_check") { if (it.getString(0) != "ok") throw IOException("damaged copy") }
    }

    private fun <T> open(file: File, key: ByteArray?, block: (SQLiteDatabase) -> T): T {
        DatabaseOpener.loadSqlCipher()
        val db = SQLiteDatabase.openDatabase(file.path, key ?: PLAIN, null, SQLiteDatabase.OPEN_READWRITE, null, null)
        return try {
            block(db)
        } finally {
            db.close()
        }
    }

    private fun SQLiteDatabase.query(sql: String, onRow: (Cursor) -> Unit) {
        rawQuery(sql, null).use { while (it.moveToNext()) onRow(it) }
    }

    private fun SQLiteDatabase.long(sql: String): Long = rawQuery(sql, null).use {
        it.moveToFirst()
        it.getLong(0)
    }

    private val AttachmentKind.table: String
        get() = when (this) {
            AttachmentKind.PHOTO -> "photos"
            AttachmentKind.AUDIO -> "audio"
        }

    private companion object {
        /** SQLCipher treats an empty key as plain SQLite. */
        val PLAIN = ByteArray(0)

        const val ID = 0
        const val OWNER = 1
        const val FILE_NAME = 2
        const val IS_ENCRYPTED = 3
    }
}
