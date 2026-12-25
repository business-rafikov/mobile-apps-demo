package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface DraftDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: DraftEntity)

    @Query("SELECT * FROM drafts WHERE owner_table = :ownerTable AND owner_id = :ownerId")
    suspend fun byOwner(ownerTable: String, ownerId: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE owner_table = :ownerTable ORDER BY updated_at DESC")
    fun observe(ownerTable: String): Flow<List<DraftEntity>>

    @Query("SELECT owner_id FROM drafts WHERE owner_table = :ownerTable AND is_new = 0")
    suspend fun savedOwnerIds(ownerTable: String): List<String>

    @Query("SELECT owner_id FROM drafts WHERE owner_table = :ownerTable AND is_new = 1")
    suspend fun newOwnerIds(ownerTable: String): List<String>

    @Query("DELETE FROM drafts WHERE owner_table = :ownerTable AND owner_id = :ownerId")
    suspend fun delete(ownerTable: String, ownerId: String)

    @Query("DELETE FROM drafts")
    suspend fun deleteAll()
}
