package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(tableName = "terms_acceptance")
internal data class TermsAcceptanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "accepted_at") val acceptedAt: Instant,
    @ColumnInfo(name = "docs_version") val docsVersion: String,
    val language: String,
    @ColumnInfo(name = "is_adult_confirmed") val isAdultConfirmed: Boolean
)

@Entity(tableName = "export_log", indices = [Index("exported_at")])
internal data class ExportLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "exported_at") val exportedAt: Instant,
    val format: String,
    @ColumnInfo(name = "record_count") val recordCount: Int,
    val target: String,
    @ColumnInfo(name = "is_encrypted") val isEncrypted: Boolean
)

@Entity(
    tableName = "sharing_log",
    indices = [Index("shared_at"), Index("export_id")],
    foreignKeys = [
        ForeignKey(
            entity = ExportLogEntity::class,
            parentColumns = ["id"],
            childColumns = ["export_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
internal data class SharingLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "shared_at") val sharedAt: Instant,
    @ColumnInfo(name = "item_kind") val itemKind: String,
    val target: String,
    @ColumnInfo(name = "is_via_chooser") val isViaChooser: Boolean,
    @ColumnInfo(name = "target_package") val targetPackage: String?,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "is_encrypted") val isEncrypted: Boolean,
    @ColumnInfo(name = "export_id") val exportId: String?
)
