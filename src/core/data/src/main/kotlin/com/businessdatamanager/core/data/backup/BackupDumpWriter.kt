package com.businessdatamanager.core.data.backup

import android.util.JsonWriter
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.OutputStream
import java.io.OutputStreamWriter

/**
 * The common part of a backup as one streamed JSON object: a table name to the array of its rows, in the order of
 * [BackupTables]. The caller owns the streams.
 */
internal class BackupDumpWriter(output: OutputStream) {
    private val writer = JsonWriter(OutputStreamWriter(output, Charsets.UTF_8)).apply { beginObject() }

    /** @param include which rows are written */
    fun table(database: SupportSQLiteDatabase, table: BackupTable, include: (BackupRow) -> Boolean = { true }) {
        writer.name(table.name).beginArray()
        val columns = table.columns.joinToString { "`${it.name}`" }
        val order = table.order?.let { " ORDER BY $it" }.orEmpty()
        database.query("SELECT $columns FROM `${table.name}`$order").use { cursor ->
            while (cursor.moveToNext()) {
                val row = LinkedHashMap<String, Any>()
                table.columns.forEachIndexed { index, column ->
                    if (!cursor.isNull(index)) {
                        row[column.name] =
                            if (column.text == null) cursor.getLong(index) else cursor.getString(index)
                    }
                }
                if (include(row)) row(row)
            }
        }
        writer.endArray()
    }

    fun finish() {
        writer.endObject()
        writer.flush()
    }

    private fun row(row: BackupRow) {
        writer.beginObject()
        row.forEach { (name, value) ->
            writer.name(name)
            if (value is Long) writer.value(value) else writer.value(value as String)
        }
        writer.endObject()
    }
}
