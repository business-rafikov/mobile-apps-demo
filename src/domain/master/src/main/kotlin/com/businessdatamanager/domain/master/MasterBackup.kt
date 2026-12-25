package com.businessdatamanager.domain.master

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.MalformedJsonException
import androidx.room.withTransaction
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.model.record.RestoredTimes
import com.businessdatamanager.domain.master.db.ItemEntity
import com.businessdatamanager.domain.master.db.MasterDatabase
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.Clock
import java.time.Instant

/**
 * The domain part of a backup: a streamed JSON dump of the `items` table (`claude/domain/main.md`, *Backup dump*).
 * The caller owns the streams; they are flushed but never closed here.
 */
internal class MasterBackup(private val items: MasterItems, private val clock: Clock = Clock.systemUTC()) {
    suspend fun write(database: MasterDatabase, output: OutputStream) {
        val dao = database.items()
        val writer = JsonWriter(OutputStreamWriter(output, Charsets.UTF_8))
        writer.beginObject().name(ITEMS).beginArray()
        var page = dao.ascendingAfter(BEFORE_ALL, "", PAGE)
        while (page.isNotEmpty()) {
            page.forEach { writeItem(writer, it) }
            val last = page.last()
            page = dao.ascendingAfter(last.createdAt, last.id, PAGE)
        }
        writer.endArray().endObject()
        writer.flush()
    }

    /**
     * Imports every item in one transaction; any invalid item rolls back the whole restore. [RestoreMode.MERGE]
     * matches items by `id` and keeps the version with the later `updated_at` (on a tie, the existing one).
     *
     * An item that is listed twice is refused, except across the pages of a merge, where the later version wins; that
     * is not looked for, because remembering every ID of a made-up backup could fill the memory.
     *
     * @throws IllegalArgumentException when the dump is malformed or an item breaks a rule of its fields
     */
    suspend fun restore(database: MasterDatabase, input: InputStream, mode: RestoreMode) {
        val dao = database.items()
        val reader = JsonReader(InputStreamReader(input, Charsets.UTF_8))
        database.withTransaction {
            if (mode == RestoreMode.REPLACE) dao.deleteAll()
            val batch = ArrayList<ItemEntity>(PAGE)
            readDump(reader, RestoredTimes(clock)) { item ->
                batch += item
                if (batch.size == PAGE) {
                    store(database, batch, mode)
                    batch.clear()
                }
            }
            store(database, batch, mode)
        }
    }

    private suspend fun store(database: MasterDatabase, batch: List<ItemEntity>, mode: RestoreMode) {
        if (batch.isEmpty()) return
        val dao = database.items()
        val ids = batch.map { it.id }
        require(ids.toSet().size == ids.size) { DUPLICATE }
        val existing = dao.versions(ids).associate { it.id to it.updatedAt }
        val chosen = if (mode == RestoreMode.MERGE) {
            batch.filter { item -> existing[item.id]?.let { item.updatedAt > it } ?: true }
        } else {
            // The table was empty: what is there came from this backup.
            require(existing.isEmpty()) { DUPLICATE }
            batch
        }
        dao.upsert(chosen)
    }

    private suspend fun readDump(reader: JsonReader, times: RestoredTimes, onItem: suspend (ItemEntity) -> Unit) =
        parsing {
            reader.beginObject()
            require(reader.nextName() == ITEMS) { "Unknown backup content" }
            reader.beginArray()
            while (reader.hasNext()) onItem(readItem(reader, times))
            reader.endArray()
            reader.endObject()
            require(reader.peek() == JsonToken.END_DOCUMENT) { "Unexpected data after the items" }
        }

    private fun writeItem(writer: JsonWriter, item: ItemEntity) {
        writer.beginObject()
        writer.name(ID).value(item.id)
        writer.name(CREATED_AT).value(item.createdAt.toEpochMilli())
        writer.name(UPDATED_AT).value(item.updatedAt.toEpochMilli())
        writer.name(TITLE).value(item.title)
        item.description?.let { writer.name(DESCRIPTION).value(it) }
        item.rate?.let { writer.name(RATE).value(it) }
        item.enabled?.let { writer.name(ENABLED).value(it) }
        item.phone?.let { writer.name(PHONE).value(it) }
        item.referenceQr?.let { writer.name(REFERENCE_QR).value(it) }
        item.barcode?.let { writer.name(BARCODE).value(it) }
        writer.endObject()
    }

    /** Reads one item and checks it exactly like a save: through the record model and its field rules. */
    private fun readItem(reader: JsonReader, times: RestoredTimes): ItemEntity {
        val strings = HashMap<String, String>()
        var createdAt: Long? = null
        var updatedAt: Long? = null
        var enabled: Boolean? = null
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            when {
                reader.peek() == JsonToken.NULL -> reader.nextNull()
                name == CREATED_AT -> createdAt = reader.nextLong()
                name == UPDATED_AT -> updatedAt = reader.nextLong()
                name == ENABLED -> enabled = reader.nextBoolean()
                name in STRING_KEYS && reader.peek() == JsonToken.STRING -> strings[name] = reader.nextString()
                else -> throw IllegalArgumentException("Unknown or mistyped item key in backup")
            }
        }
        reader.endObject()
        // The derived columns are not part of the dump; toEntity below computes them.
        val raw = ItemEntity(
            id = requireNotNull(strings[ID]) { "Item without id in backup" },
            createdAt = times.past(requireNotNull(createdAt) { "Item without created_at in backup" }),
            updatedAt = times.past(requireNotNull(updatedAt) { "Item without updated_at in backup" }),
            title = requireNotNull(strings[TITLE]) { "Item without title in backup" },
            description = strings[DESCRIPTION],
            rate = strings[RATE],
            enabled = enabled,
            phone = strings[PHONE],
            referenceQr = strings[REFERENCE_QR],
            barcode = strings[BARCODE],
            titleCollation = ByteArray(0),
            titleCollationLocale = "",
            titleSearch = "",
            titleSearchPlain = "",
            descriptionSearch = null,
            descriptionSearchPlain = null
        )
        return items.toEntity(items.toRecord(raw))
    }

    /** Turns the reader's errors for malformed JSON into the restore's error type. */
    private inline fun <T> parsing(block: () -> T): T = try {
        block()
    } catch (e: IllegalStateException) {
        throw IllegalArgumentException("Malformed backup", e)
    } catch (e: NumberFormatException) {
        throw IllegalArgumentException("Malformed backup", e)
    } catch (e: MalformedJsonException) {
        throw IllegalArgumentException("Malformed backup", e)
    }

    companion object {
        /** Version of the dump format; a new version adds a reader for the old one (`claude/domain/main.md`). */
        const val SCHEMA_VERSION = 1

        private const val DUPLICATE = "Duplicate item id in backup"
        private const val PAGE = 500
        private val BEFORE_ALL: Instant = Instant.ofEpochMilli(Long.MIN_VALUE)
        private const val ITEMS = "items"
        private const val ID = "id"
        private const val CREATED_AT = "created_at"
        private const val UPDATED_AT = "updated_at"
        private const val TITLE = "title"
        private const val DESCRIPTION = "description"
        private const val RATE = "rate"
        private const val ENABLED = "enabled"
        private const val PHONE = "phone"
        private const val REFERENCE_QR = "reference_qr"
        private const val BARCODE = "barcode"
        private val STRING_KEYS = setOf(ID, TITLE, DESCRIPTION, RATE, PHONE, REFERENCE_QR, BARCODE)
    }
}
