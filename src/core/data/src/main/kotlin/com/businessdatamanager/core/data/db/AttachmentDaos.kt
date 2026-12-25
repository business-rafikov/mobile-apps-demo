package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface PhotoDao {
    @Insert
    suspend fun insert(photo: PhotoEntity)

    @Query("SELECT * FROM photos WHERE owner_table = :ownerTable AND owner_id = :ownerId ORDER BY position")
    suspend fun forOwner(ownerTable: String, ownerId: String): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE owner_table = :ownerTable AND owner_id = :ownerId ORDER BY position")
    fun observeForOwner(ownerTable: String, ownerId: String): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE id = :id")
    suspend fun byId(id: String): PhotoEntity?

    @Query("SELECT COUNT(*) FROM photos WHERE owner_table = :ownerTable AND owner_id = :ownerId")
    suspend fun count(ownerTable: String, ownerId: String): Int

    @Query("SELECT DISTINCT owner_id FROM photos WHERE owner_table = :ownerTable")
    suspend fun ownerIds(ownerTable: String): List<String>

    @Query("SELECT * FROM photos WHERE is_encrypted = 1")
    suspend fun encrypted(): List<PhotoEntity>

    @Query("SELECT * FROM photos")
    suspend fun all(): List<PhotoEntity>

    @Query("UPDATE photos SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Transaction
    suspend fun reorder(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> setPosition(id, index) }
    }

    @Query("DELETE FROM photos WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
internal interface AudioDao {
    @Insert
    suspend fun insert(clip: AudioEntity)

    @Query("SELECT * FROM audio WHERE owner_table = :ownerTable AND owner_id = :ownerId ORDER BY position")
    suspend fun forOwner(ownerTable: String, ownerId: String): List<AudioEntity>

    @Query("SELECT * FROM audio WHERE owner_table = :ownerTable AND owner_id = :ownerId ORDER BY position")
    fun observeForOwner(ownerTable: String, ownerId: String): Flow<List<AudioEntity>>

    @Query("SELECT * FROM audio WHERE id = :id")
    suspend fun byId(id: String): AudioEntity?

    @Query("SELECT COUNT(*) FROM audio WHERE owner_table = :ownerTable AND owner_id = :ownerId")
    suspend fun count(ownerTable: String, ownerId: String): Int

    @Query("SELECT DISTINCT owner_id FROM audio WHERE owner_table = :ownerTable")
    suspend fun ownerIds(ownerTable: String): List<String>

    @Query("SELECT * FROM audio WHERE is_encrypted = 1")
    suspend fun encrypted(): List<AudioEntity>

    @Query("SELECT * FROM audio")
    suspend fun all(): List<AudioEntity>

    @Query("UPDATE audio SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Transaction
    suspend fun reorder(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> setPosition(id, index) }
    }

    @Query("DELETE FROM audio WHERE id = :id")
    suspend fun delete(id: String)
}
