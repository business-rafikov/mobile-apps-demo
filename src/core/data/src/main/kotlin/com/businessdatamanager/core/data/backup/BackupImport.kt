package com.businessdatamanager.core.data.backup

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.model.record.RestoredTimes

/**
 * Writes the rows of a backup into `common.db` and `system.db` (`claude/data/data-lifecycle.md`, *Restore*). Runs
 * inside a transaction of both.
 *
 * @param times limits when something can have happened
 * @param isEncrypted whether the file of a restored photo or clip is stored encrypted
 */
internal class BackupImport(
    private val common: SupportSQLiteDatabase,
    private val system: SupportSQLiteDatabase,
    private val times: RestoredTimes,
    private val isEncrypted: (BackupRow, AttachmentKind) -> Boolean
) {
    /** Groups of the backup that are the same as one on the device, by their ID in the backup. */
    private val sameGroups = HashMap<String, String>()

    /** Contacts restored without their link to a phone contact, because another contact has it. */
    var droppedLinks = 0
        private set

    /** Removes what the backup replaces; drafts and the photos and clips of new, unsaved records stay. */
    fun clear() {
        BackupTables.system.asReversed().forEach { system.execSQL("DELETE FROM `${it.name}`") }
        BackupTables.common.asReversed().forEach { table ->
            val isAttachment = table.name == BackupTables.PHOTOS || table.name == BackupTables.AUDIO
            val drafts = " WHERE owner_id NOT IN (SELECT owner_id FROM drafts WHERE is_new = 1)"
            common.execSQL("DELETE FROM `${table.name}`${if (isAttachment) drafts else ""}")
        }
    }

    fun add(table: BackupTable, restored: BackupRow) {
        val row = restored + table.columns.filter { it.isPast }
            .associate { it.name to times.past(restored.getValue(it.name) as Long).toEpochMilli() }
        when (table.name) {
            BackupTables.GROUPS -> group(row)
            BackupTables.CONTACTS -> newest(table, contact(row))
            BackupTables.LOCATIONS, BackupTables.TASKS -> newest(table, row)
            BackupTables.CATEGORIES -> insert(common, table, category(row))
            BackupTables.CONTACT_GROUPS -> insert(common, table, membership(row))
            BackupTables.PHOTOS -> attachment(table, AttachmentKind.PHOTO, row)
            BackupTables.AUDIO -> attachment(table, AttachmentKind.AUDIO, row)
            else -> insert(if (table in BackupTables.system) system else common, table, row)
        }
    }

    private fun group(row: BackupRow) {
        val id = row.id
        val isKnown = common.exists("SELECT 1 FROM groups WHERE id = ?", id)
        val same = if (isKnown) {
            null
        } else {
            common.text("SELECT id FROM groups WHERE type = ? AND name = ?", row["type"], row["name"])
        }
        if (same != null) {
            sameGroups[id] = same
        } else if (!isKnown) {
            common.insertRow(BackupTables.GROUPS, row)
        }
    }

    private fun membership(row: BackupRow): BackupRow =
        sameGroups[row[BackupTables.GROUP_ID]]?.let { row + (BackupTables.GROUP_ID to it) } ?: row

    /** A subcategory whose main category became a subcategory on the device is restored as a main category. */
    private fun category(row: BackupRow): BackupRow {
        val parent = row[BackupTables.PARENT_ID] ?: return row
        val isMain = common.exists("SELECT 1 FROM categories WHERE id = ? AND parent_id IS NULL", parent)
        return if (isMain) row else row - BackupTables.PARENT_ID
    }

    private fun contact(row: BackupRow): BackupRow {
        val key = row[BackupTables.DEVICE_CONTACT_KEY] ?: return row
        val isTaken = isNewer(BackupTables.CONTACTS, row) &&
            common.exists("SELECT 1 FROM contacts WHERE device_contact_key = ? AND id <> ?", key, row.id)
        if (isTaken) droppedLinks++
        return if (isTaken) row - BackupTables.DEVICE_CONTACT_KEY else row
    }

    /** The later change wins; on a tie the row on the device stays. */
    private fun newest(table: BackupTable, row: BackupRow) {
        if (!isNewer(table.name, row)) return
        // Never replaced by delete and insert: that would delete the links of the row.
        val changed = common.update(
            table.name,
            SQLiteDatabase.CONFLICT_ABORT,
            values(table.columns.associate { it.name to row[it.name] }),
            "id = ?",
            arrayOf(row.id)
        )
        if (changed == 0) common.insertRow(table.name, row)
    }

    private fun isNewer(table: String, row: BackupRow): Boolean = !common.exists(
        "SELECT 1 FROM `$table` WHERE id = ? AND updated_at >= ?",
        row.id,
        row.getValue(BackupTables.UPDATED_AT)
    )

    /** Photos and clips never change; new ones follow those the owner already has. */
    private fun attachment(table: BackupTable, kind: AttachmentKind, row: BackupRow) {
        if (common.exists("SELECT 1 FROM `${table.name}` WHERE id = ?", row.id)) return
        val position = common.number(
            "SELECT COALESCE(MAX(position) + 1, 0) FROM `${table.name}` WHERE owner_table = ? AND owner_id = ?",
            row.getValue(BackupTables.OWNER_TABLE),
            row.getValue(BackupTables.OWNER_ID)
        )
        val stored = mapOf(
            BackupTables.POSITION to position,
            "file_name" to BackupTables.fileName(kind, row),
            "is_encrypted" to if (isEncrypted(row, kind)) 1L else 0L
        )
        common.insertRow(table.name, row + stored)
    }

    /** Rows without a time of change: the one on the device stays. */
    private fun insert(database: SupportSQLiteDatabase, table: BackupTable, row: BackupRow) {
        val keys = table.columns.filter { it.name == BackupTables.ID }.ifEmpty { table.columns }.map { it.name }
        val where = keys.joinToString(" AND ") { "`$it` = ?" }
        val isKnown = database.exists("SELECT 1 FROM `${table.name}` WHERE $where", *keys.map(row::get).toTypedArray())
        if (!isKnown) database.insertRow(table.name, row)
    }
}

private val BackupRow.id: String get() = getValue(BackupTables.ID) as String

private fun values(row: Map<String, Any?>) = ContentValues().apply {
    row.forEach { (name, value) ->
        when (value) {
            null -> putNull(name)
            is Long -> put(name, value)
            else -> put(name, value as String)
        }
    }
}

private fun SupportSQLiteDatabase.insertRow(table: String, row: BackupRow) {
    insert(table, SQLiteDatabase.CONFLICT_ABORT, values(row))
}

private fun SupportSQLiteDatabase.exists(sql: String, vararg args: Any?): Boolean = query(sql, args).use {
    it.moveToFirst()
}

private fun SupportSQLiteDatabase.text(sql: String, vararg args: Any?): String? = query(sql, args).use {
    if (it.moveToFirst()) it.getString(0) else null
}

private fun SupportSQLiteDatabase.number(sql: String, vararg args: Any?): Long = query(sql, args).use {
    it.moveToFirst()
    it.getLong(0)
}
