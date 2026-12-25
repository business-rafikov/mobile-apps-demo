package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(
    tableName = "tasks",
    indices = [Index("assignee_id"), Index("created_at"), Index("deadline_at")],
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["assignee_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
internal data class TaskEntity(
    @PrimaryKey val id: String,
    val description: String,
    val details: String?,
    val severity: String,
    val type: String,
    @ColumnInfo(name = "assignee_id") val assigneeId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "deadline_at") val deadlineAt: Instant?,
    /** Plain decimal text (claude/data/common-db.md, *Money*). */
    val cost: String?,
    @ColumnInfo(name = "is_done") val isDone: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant
)

@Entity(
    tableName = "task_contacts",
    primaryKeys = ["task_id", "contact_id"],
    indices = [Index("contact_id")],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class TaskContactEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "contact_id") val contactId: String
)

@Entity(
    tableName = "task_items",
    primaryKeys = ["task_id", "item_id"],
    indices = [Index("item_id")],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class TaskItemEntity(
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "item_id") val itemId: String
)
