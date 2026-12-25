package com.businessdatamanager.domain.master.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** List pages are built by `MasterListQuery`; the backup reads oldest first by `(created_at, id)`. */
@Dao
@Suppress("TooManyFunctions") // One query per access path of the record store.
internal interface ItemDao {
    /** Counts with the list's filters and search (`MasterListQuery`). */
    @RawQuery
    suspend fun count(query: SupportSQLiteQuery): Int

    /** One page of the list in one of its orders (`MasterListQuery`). */
    @RawQuery(observedEntities = [ItemEntity::class])
    suspend fun page(query: SupportSQLiteQuery): List<ItemEntity>

    @Query("SELECT id, title FROM items WHERE title_collation_locale != :tag LIMIT :limit")
    suspend fun staleTitles(tag: String, limit: Int): List<ItemTitle>

    @Query("UPDATE items SET title_collation = :key, title_collation_locale = :tag WHERE id = :id")
    suspend fun setCollation(id: String, key: ByteArray, tag: String)

    /** Oldest first, for the backup dump. */
    @Query(
        "SELECT * FROM items WHERE created_at > :createdAt OR (created_at = :createdAt AND id > :id) " +
            "ORDER BY created_at, id LIMIT :limit"
    )
    suspend fun ascendingAfter(createdAt: Instant, id: String, limit: Int): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun load(id: String): ItemEntity?

    @Query("SELECT * FROM items WHERE id = :id")
    fun observe(id: String): Flow<ItemEntity?>

    @Query("SELECT id FROM items WHERE id IN (:ids)")
    suspend fun existing(ids: List<String>): List<String>

    @Query("SELECT id, updated_at FROM items WHERE id IN (:ids)")
    suspend fun versions(ids: List<String>): List<ItemVersion>

    @Upsert
    suspend fun upsert(items: List<ItemEntity>)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun delete(ids: List<String>)

    @Query("SELECT id FROM items WHERE created_at < :cutoff")
    suspend fun idsCreatedBefore(cutoff: Instant): List<String>

    @Query("SELECT COUNT(*) FROM items WHERE created_at < :cutoff")
    suspend fun countCreatedBefore(cutoff: Instant): Int

    @Query("DELETE FROM items WHERE created_at < :cutoff")
    suspend fun deleteCreatedBefore(cutoff: Instant)

    @Query("DELETE FROM items")
    suspend fun deleteAll()
}
