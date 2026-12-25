package com.businessdatamanager.core.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.businessdatamanager.core.data.db.ContactGroupEntity
import com.businessdatamanager.core.data.db.GroupEntity
import com.businessdatamanager.core.data.db.ItemContactEntity
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Contact groups and the contacts' memberships (`claude/data/common-db.md`, `groups`, `contact_groups`). Business
 * logic finds groups by [GroupType], never by ID or name.
 */
class GroupService internal constructor(private val source: CommonDatabaseSource) {
    suspend fun create(name: String, type: GroupType = GroupType.OTHERS, id: String = Validation.newId()): Group {
        Validation.requireUuid(id, "id")
        val entity = GroupEntity(id, Validation.text(name, Validation.MAX_NAME, "name"), type.key)
        source.database().groups().insert(entity)
        return entity.toModel()
    }

    suspend fun update(id: String, name: String, type: GroupType) {
        val dao = source.database().groups()
        requireNotNull(dao.byId(id)) { "unknown group" }
        dao.update(GroupEntity(id, Validation.text(name, Validation.MAX_NAME, "name"), type.key))
    }

    suspend fun get(id: String): Group? = source.database().groups().byId(id)?.toModel()

    /** Unsorted: the UI sorts with the locale collator. */
    fun observeAll(): Flow<List<Group>> = flow {
        source.database().groups().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    /** Member contacts: when > 0, the UI warns before deleting (`claude/data/common-db.md`, `groups`, *Delete*). */
    suspend fun memberCount(id: String): Int = source.database().groups().memberCount(id)

    /** Deletes the group and its memberships; the contacts stay. */
    suspend fun delete(id: String) = source.database().groups().delete(id)

    suspend fun deleteAll() = source.database().groups().deleteAll()

    suspend fun groupsOf(contactId: String): Set<String> = source.database().contactGroups().groupIds(contactId).toSet()

    /** Replaces the contact's groups in one transaction; groups deleted meanwhile are left out. */
    suspend fun setGroups(contactId: String, groupIds: Set<String>) {
        val groups = source.database().groups()
        val existing = groupIds.filter { groups.byId(it) != null }
        source.database().contactGroups().replace(contactId, existing.map { ContactGroupEntity(contactId, it) })
    }

    /** Every contact's groups, for lists. */
    fun observeMemberships(): Flow<Map<String, Set<String>>> = flow {
        source.database().contactGroups().observeAll()
            .map { links -> links.groupBy({ it.contactId }, { it.groupId }).mapValues { (_, ids) -> ids.toSet() } }
            .collect { emit(it) }
    }

    private fun GroupEntity.toModel() = Group(id, name, GroupType.fromKey(type))
}

/** Which contacts each domain item is related to (`claude/data/common-db.md`, `item_contacts`). */
class ItemContactService internal constructor(private val source: CommonDatabaseSource) {
    suspend fun contactsOf(itemId: String): Set<String> = source.database().itemContacts().contactIds(itemId).toSet()

    /** Replaces the item's related contacts in one transaction; contacts deleted meanwhile are left out. */
    suspend fun setContacts(itemId: String, contactIds: Set<String>) {
        val contacts = source.database().contacts()
        val existing = contactIds.filter { contacts.byId(it) != null }
        source.database().itemContacts()
            .replace(itemId, existing.map { ItemContactEntity(itemId, it) })
    }

    /** After the domain deleted items (`claude/main/branches.md`). */
    suspend fun deleteForItems(itemIds: Set<String>) {
        val dao = source.database().itemContacts()
        itemIds.forEach { dao.deleteForItem(it) }
    }

    suspend fun deleteAll() = source.database().itemContacts().deleteAll()

    internal suspend fun itemIds(): Set<String> = source.database().itemContacts().allItemIds().toSet()
}

/**
 * Creates one group per [GroupType], in order, when `common.db` is created: on first start and again after the file
 * was deleted (`claude/data/common-db.md`, `groups`, *Default groups*).
 */
internal class DefaultGroups(private val names: DefaultGroupNames) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        GroupType.entries.forEach { type ->
            val values = ContentValues().apply {
                put("id", Validation.newId())
                put("name", names.name(type).take(Validation.MAX_NAME))
                put("type", type.key)
            }
            db.insert("groups", SQLiteDatabase.CONFLICT_ABORT, values)
        }
    }
}
