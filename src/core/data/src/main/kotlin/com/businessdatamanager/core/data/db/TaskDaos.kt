package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
internal interface TaskDao {
    @Insert
    suspend fun insert(task: TaskEntity)

    @Update
    suspend fun update(task: TaskEntity): Int

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun byId(id: String): TaskEntity?

    /** The earliest deadline first, then the tasks without one, newest first (`claude/features/tasks.md`). */
    @Query("SELECT * FROM tasks ORDER BY deadline_at IS NULL, deadline_at, created_at DESC, id")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT id FROM tasks WHERE id IN (:ids)")
    suspend fun existingIds(ids: List<String>): List<String>

    @Query("SELECT id FROM tasks")
    suspend fun allIds(): List<String>

    @Query("SELECT COUNT(*) FROM tasks WHERE created_at < :cutoff")
    suspend fun countCreatedBefore(cutoff: Instant): Int

    @Query("SELECT id FROM tasks WHERE created_at < :cutoff")
    suspend fun idsCreatedBefore(cutoff: Instant): List<String>

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
internal interface TaskContactDao {
    @Insert
    suspend fun insert(links: List<TaskContactEntity>)

    @Query("DELETE FROM task_contacts WHERE task_id = :taskId")
    suspend fun deleteForTask(taskId: String)

    @Transaction
    suspend fun replace(taskId: String, links: List<TaskContactEntity>) {
        deleteForTask(taskId)
        insert(links)
    }

    @Query("SELECT contact_id FROM task_contacts WHERE task_id = :taskId")
    suspend fun contactIds(taskId: String): List<String>
}

@Dao
internal interface TaskItemDao {
    @Insert
    suspend fun insert(links: List<TaskItemEntity>)

    @Query("DELETE FROM task_items WHERE task_id = :taskId")
    suspend fun deleteForTask(taskId: String)

    @Transaction
    suspend fun replace(taskId: String, links: List<TaskItemEntity>) {
        deleteForTask(taskId)
        insert(links)
    }

    @Query("SELECT item_id FROM task_items WHERE task_id = :taskId")
    suspend fun itemIds(taskId: String): List<String>

    @Query("SELECT DISTINCT item_id FROM task_items")
    suspend fun allItemIds(): List<String>

    @Query("DELETE FROM task_items WHERE item_id = :itemId")
    suspend fun deleteForItem(itemId: String)

    @Query("DELETE FROM task_items")
    suspend fun deleteAll()
}
