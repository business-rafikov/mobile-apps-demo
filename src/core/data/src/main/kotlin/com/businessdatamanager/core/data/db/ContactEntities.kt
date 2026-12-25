package com.businessdatamanager.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

// Tables and columns exactly as in claude/data/common-db.md; change both together.

@Entity(
    tableName = "contacts",
    indices = [Index("name"), Index(value = ["device_contact_key"], unique = true)]
)
internal data class ContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String?,
    val whatsapp: String?,
    val telegram: String?,
    val wechat: String?,
    val facebook: String?,
    val snapchat: String?,
    val zalo: String?,
    val line: String?,
    val kakaotalk: String?,
    val viber: String?,
    val discord: String?,
    @ColumnInfo(name = "slack_workspace") val slackWorkspace: String?,
    @ColumnInfo(name = "slack_member_id") val slackMemberId: String?,
    @ColumnInfo(name = "general_messenger") val generalMessenger: String?,
    @ColumnInfo(name = "general_id") val generalId: String?,
    @ColumnInfo(name = "device_contact_key") val deviceContactKey: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant
)

@Entity(tableName = "groups", indices = [Index("type"), Index("name")])
internal data class GroupEntity(@PrimaryKey val id: String, val name: String, val type: String)

@Entity(
    tableName = "contact_groups",
    primaryKeys = ["contact_id", "group_id"],
    indices = [Index("group_id")],
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class ContactGroupEntity(
    @ColumnInfo(name = "contact_id") val contactId: String,
    @ColumnInfo(name = "group_id") val groupId: String
)

@Entity(
    tableName = "item_contacts",
    primaryKeys = ["item_id", "contact_id"],
    indices = [Index("contact_id")],
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class ItemContactEntity(
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "contact_id") val contactId: String
)
