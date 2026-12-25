package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(tableName = "photos", indices = [Index("owner_table", "owner_id", "position")])
internal data class PhotoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "owner_table") val ownerTable: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    val position: Int,
    @ColumnInfo(name = "is_encrypted") val isEncrypted: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Instant
)

@Entity(tableName = "audio", indices = [Index("owner_table", "owner_id", "position")])
internal data class AudioEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "owner_table") val ownerTable: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    val position: Int,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "is_encrypted") val isEncrypted: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Instant
)
