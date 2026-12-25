package com.businessdatamanager.domain.master.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

// Table and columns exactly as in claude/domain/domain-db.md; change both together.

/**
 * One master item. [rate] is a `BigDecimal` in plain notation and [referenceQr] / [barcode] are scanned-code JSON;
 * the record store converts them (`MasterItems`). The last six columns are derived from the title and description for
 * sorting and search (`claude/domain/domain-db.md`, *Derived columns*) and never leave the record store.
 */
@Entity(
    tableName = "items",
    // Every order of the list, alone and behind the filter, so a page never sorts the whole table.
    indices = [
        Index("created_at", "id"),
        Index("title_collation", "id"),
        Index("enabled", "created_at", "id"),
        Index("enabled", "title_collation", "id")
    ]
)
@Suppress("ArrayInDataClass") // Entities are never compared; records are.
internal data class ItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
    val title: String,
    val description: String?,
    val rate: String?,
    val enabled: Boolean?,
    val phone: String?,
    @ColumnInfo(name = "reference_qr") val referenceQr: String?,
    val barcode: String?,
    @ColumnInfo(name = "title_collation") val titleCollation: ByteArray,
    @ColumnInfo(name = "title_collation_locale") val titleCollationLocale: String,
    @ColumnInfo(name = "title_search") val titleSearch: String,
    @ColumnInfo(name = "title_search_plain") val titleSearchPlain: String,
    @ColumnInfo(name = "description_search") val descriptionSearch: String?,
    @ColumnInfo(name = "description_search_plain") val descriptionSearchPlain: String?
)

/** A title whose collation key was made for another locale. */
internal data class ItemTitle(val id: String, val title: String)

/** When an existing item was last changed; used by the merge restore. */
internal data class ItemVersion(val id: String, @ColumnInfo(name = "updated_at") val updatedAt: Instant)
