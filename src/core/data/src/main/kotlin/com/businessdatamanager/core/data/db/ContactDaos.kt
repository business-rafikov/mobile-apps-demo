package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ContactDao {
    @Insert
    suspend fun insert(contact: ContactEntity)

    @Update
    suspend fun update(contact: ContactEntity): Int

    @Query("SELECT * FROM contacts WHERE id = :id")
    suspend fun byId(id: String): ContactEntity?

    /** Sorted by the locale collator in the UI (claude/main/localization.md §5). */
    @Query("SELECT * FROM contacts")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT COUNT(*) FROM tasks WHERE assignee_id = :id")
    suspend fun assignedTaskCount(id: String): Int

    @Query("SELECT COUNT(*) FROM task_contacts WHERE contact_id = :id")
    suspend fun relatedTaskCount(id: String): Int

    @Query("SELECT COUNT(*) FROM item_contacts WHERE contact_id = :id")
    suspend fun relatedItemCount(id: String): Int

    @Query("SELECT * FROM contacts WHERE device_contact_key = :key")
    suspend fun byDeviceContactKey(key: String): ContactEntity?

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM contacts")
    suspend fun deleteAll()
}

@Dao
internal interface GroupDao {
    @Insert
    suspend fun insert(group: GroupEntity)

    @Update
    suspend fun update(group: GroupEntity): Int

    @Query("SELECT * FROM groups WHERE id = :id")
    suspend fun byId(id: String): GroupEntity?

    /** Sorted by the locale collator in the UI (claude/main/localization.md §5). */
    @Query("SELECT * FROM groups")
    fun observeAll(): Flow<List<GroupEntity>>

    @Query("SELECT COUNT(*) FROM contact_groups WHERE group_id = :id")
    suspend fun memberCount(id: String): Int

    @Query("DELETE FROM groups WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM groups")
    suspend fun deleteAll()
}

@Dao
internal interface ContactGroupDao {
    @Insert
    suspend fun insert(links: List<ContactGroupEntity>)

    @Query("DELETE FROM contact_groups WHERE contact_id = :contactId")
    suspend fun deleteForContact(contactId: String)

    @Transaction
    suspend fun replace(contactId: String, links: List<ContactGroupEntity>) {
        deleteForContact(contactId)
        insert(links)
    }

    @Query("SELECT group_id FROM contact_groups WHERE contact_id = :contactId")
    suspend fun groupIds(contactId: String): List<String>

    @Query("SELECT * FROM contact_groups")
    fun observeAll(): Flow<List<ContactGroupEntity>>
}

@Dao
internal interface ItemContactDao {
    @Insert
    suspend fun insert(links: List<ItemContactEntity>)

    @Query("DELETE FROM item_contacts WHERE item_id = :itemId")
    suspend fun deleteForItem(itemId: String)

    @Transaction
    suspend fun replace(itemId: String, links: List<ItemContactEntity>) {
        deleteForItem(itemId)
        insert(links)
    }

    @Query("SELECT contact_id FROM item_contacts WHERE item_id = :itemId")
    suspend fun contactIds(itemId: String): List<String>

    @Query("SELECT DISTINCT item_id FROM item_contacts")
    suspend fun allItemIds(): List<String>

    @Query("DELETE FROM item_contacts")
    suspend fun deleteAll()
}
