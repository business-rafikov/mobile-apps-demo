package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(
    tableName = "categories",
    indices = [Index("parent_id")],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class CategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    val name: String
)

@Entity(
    tableName = "item_categories",
    primaryKeys = ["item_id", "category_id"],
    indices = [Index("category_id")],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class ItemCategoryEntity(
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "category_id") val categoryId: String
)
