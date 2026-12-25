package com.businessdatamanager.domain.master

import androidx.sqlite.db.SimpleSQLiteQuery
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.record.FilterValue
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.domain.master.db.ItemEntity

/** The master list orders (`claude/domain/main.md`, *List*); the first is the default. */
internal enum class MasterSort(val id: String) {
    NEWEST("newest"),
    OLDEST("oldest"),
    TITLE("title");

    companion object {
        fun of(id: String?): MasterSort = if (id == null) {
            NEWEST
        } else {
            requireNotNull(entries.firstOrNull { it.id == id }) { "Unknown sort option" }
        }
    }
}

/**
 * Builds the SQL of the master list (`claude/domain/domain-db.md`, *Derived columns*): the `enabled` filter, the search
 * in the folded title and description columns, the restriction to given IDs, and the keyset of each order with `id` as
 * the tie-breaker. Every value is a bound argument; the SQL text holds only column names.
 */
internal class MasterListQuery(query: RecordQuery) {
    val sort: MasterSort = MasterSort.of(query.sortId)
    private val conditions = mutableListOf<String>()
    private val args = mutableListOf<Any?>()

    init {
        query.filters.forEach { (id, value) ->
            require(id == ENABLED_FILTER) { "Unknown filter" }
            when (value) {
                FilterValue.NotSet -> conditions += "enabled IS NULL"

                is FilterValue.Equals -> {
                    val enabled = requireNotNull(value.value as? FieldValue.Bool) { "Invalid filter value" }
                    conditions += "enabled = ?"
                    args += if (enabled.value) 1 else 0
                }
            }
        }
        query.search?.let { search ->
            val text = search.folded
            if (text.isNotEmpty()) {
                val suffix = if (search.foldDiacritics) "_plain" else ""
                conditions += "(instr(title_search$suffix, ?) > 0 OR instr(description_search$suffix, ?) > 0)"
                args += text
                args += text
            }
        }
        query.ids?.let(::restrictTo)
    }

    /**
     * Any number of IDs in two arguments, whatever SQLite's limit of bound parameters: their count and their texts one
     * after another in a blob, which the query cuts into pieces of the fixed UUID length.
     */
    private fun restrictTo(ids: Set<RecordId>) {
        if (ids.isEmpty()) {
            conditions += "0"
            return
        }
        conditions += "id IN (WITH RECURSIVE part(n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM part WHERE n + 1 < ?) " +
            "SELECT CAST(substr(list.ids, n * $ID_LENGTH + 1, $ID_LENGTH) AS TEXT) FROM part, (SELECT ? AS ids) AS list)"
        args += ids.size
        args += ids.joinToString("") { id -> id.value.also { check(it.length == ID_LENGTH) } }.toByteArray()
    }

    fun count() = SimpleSQLiteQuery("SELECT COUNT(*) FROM items${where(conditions)}", args.toTypedArray())

    fun page(after: PageKey?, limit: Int): SimpleSQLiteQuery {
        val pageConditions = conditions.toMutableList()
        val pageArgs = args.toMutableList()
        after?.let { key ->
            val (condition, values) = keyset(key)
            pageConditions += condition
            pageArgs.addAll(values)
        }
        pageArgs += limit
        return SimpleSQLiteQuery(
            "SELECT * FROM items${where(pageConditions)} ORDER BY ${order()} LIMIT ?",
            pageArgs.toTypedArray()
        )
    }

    /** The cursor after [last]; it names its order, so a key is never used with another one. */
    fun keyOf(last: ItemEntity): PageKey = PageKey(
        when (sort) {
            MasterSort.NEWEST, MasterSort.OLDEST -> "${sort.id}:${last.createdAt.toEpochMilli()}:${last.id}"
            MasterSort.TITLE -> "${sort.id}:${last.titleCollation.toHex()}:${last.id}"
        }
    )

    private fun order(): String = when (sort) {
        MasterSort.NEWEST -> "created_at DESC, id DESC"
        MasterSort.OLDEST -> "created_at ASC, id ASC"
        MasterSort.TITLE -> "title_collation ASC, id ASC"
    }

    /** The first comparison alone lets SQLite start at the cursor instead of reading the index from its beginning. */
    private fun keyset(key: PageKey): Pair<String, List<Any>> {
        val parts = key.value.split(':')
        require(parts.size == KEY_PARTS && parts[0] == sort.id) { "Invalid page key" }
        val id = RecordId(parts[2]).value
        return when (sort) {
            MasterSort.NEWEST -> "created_at <= ? AND (created_at < ? OR id < ?)" to millis(parts[1], id)

            MasterSort.OLDEST -> "created_at >= ? AND (created_at > ? OR id > ?)" to millis(parts[1], id)

            MasterSort.TITLE -> {
                val collation = parts[1].fromHex()
                "title_collation >= ? AND (title_collation > ? OR id > ?)" to listOf(collation, collation, id)
            }
        }
    }

    private fun millis(text: String, id: String): List<Any> {
        val millis = requireNotNull(text.toLongOrNull()) { "Invalid page key" }
        return listOf(millis, millis, id)
    }

    private fun where(parts: List<String>) = if (parts.isEmpty()) "" else " WHERE " + parts.joinToString(" AND ")

    companion object {
        const val ENABLED_FILTER = "enabled"
        private const val KEY_PARTS = 3

        /** A UUID as text. */
        private const val ID_LENGTH = 36
        private const val HEX_RADIX = 16
        private const val BYTE_MASK = 0xFF

        /** ASCII hex digits whatever the default locale. */
        private fun ByteArray.toHex(): String = buildString(size * 2) {
            for (byte in this@toHex) {
                val value = byte.toInt() and BYTE_MASK
                append(Character.forDigit(value / HEX_RADIX, HEX_RADIX))
                append(Character.forDigit(value % HEX_RADIX, HEX_RADIX))
            }
        }

        private fun String.fromHex(): ByteArray {
            require(length % 2 == 0 && all { Character.digit(it, HEX_RADIX) >= 0 }) { "Invalid page key" }
            return chunked(2).map { it.toInt(HEX_RADIX).toByte() }.toByteArray()
        }
    }
}
