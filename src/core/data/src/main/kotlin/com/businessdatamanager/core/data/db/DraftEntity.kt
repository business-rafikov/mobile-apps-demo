package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import java.time.Instant

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(tableName = "drafts", primaryKeys = ["owner_table", "owner_id"], indices = [Index("updated_at")])
internal data class DraftEntity(
    @ColumnInfo(name = "owner_table") val ownerTable: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "is_new") val isNew: Boolean,
    @ColumnInfo(name = "values_json") val valuesJson: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant
)
