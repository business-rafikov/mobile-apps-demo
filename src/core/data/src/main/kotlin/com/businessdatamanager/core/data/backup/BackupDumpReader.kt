package com.businessdatamanager.core.data.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.MalformedJsonException
import java.io.EOFException
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Reads the dump and checks every value.
 *
 * @throws IllegalArgumentException when it is malformed or a value breaks a rule of its column
 */
internal inline fun readBackupDump(input: InputStream, onRow: (BackupTable, BackupRow) -> Unit) {
    val reader = JsonReader(InputStreamReader(input, Charsets.UTF_8))
    json { reader.beginObject() }
    BackupTables.all.forEach { table ->
        require(json { reader.nextName() } == table.name) { "Unknown backup content" }
        json { reader.beginArray() }
        while (json { reader.hasNext() }) onRow(table, json { readRow(reader, table) })
        json { reader.endArray() }
    }
    json { reader.endObject() }
    require(json { reader.peek() } == JsonToken.END_DOCUMENT) { "Unexpected data after the tables" }
}

/** Turns the reader's errors for malformed JSON into [IllegalArgumentException]. */
internal inline fun <T> json(block: () -> T): T = try {
    block()
} catch (e: IllegalStateException) {
    throw IllegalArgumentException("Malformed backup", e)
} catch (e: MalformedJsonException) {
    throw IllegalArgumentException("Malformed backup", e)
} catch (e: EOFException) {
    throw IllegalArgumentException("Truncated backup", e)
}

internal fun readRow(reader: JsonReader, table: BackupTable): BackupRow {
    val row = LinkedHashMap<String, Any>()
    reader.beginObject()
    while (reader.hasNext()) {
        val column = requireNotNull(table.byName[reader.nextName()]) { "Unknown column in ${table.name}" }
        row[column.name] = value(reader, column)
    }
    reader.endObject()
    table.columns.forEach { require(!it.isRequired || it.name in row) { "${it.name} missing in ${table.name}" } }
    table.check(row)
    return row
}

private fun value(reader: JsonReader, column: BackupColumn): Any {
    val text = column.text
    return if (text != null) {
        require(reader.peek() == JsonToken.STRING) { "${column.name} is not a text" }
        text(reader.nextString())
    } else {
        // NumberFormatException is an IllegalArgumentException.
        reader.nextLong().also { require(column.number?.invoke(it) != false) { "${column.name} is out of range" } }
    }
}
