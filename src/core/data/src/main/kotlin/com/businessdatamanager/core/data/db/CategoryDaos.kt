package com.businessdatamanager.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
internal interface CategoryDao {
    @Insert
    suspend fun insert(category: CategoryEntity)

    @Update
    suspend fun update(category: CategoryEntity): Int

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun byId(id: String): CategoryEntity?

    @Query("SELECT * FROM categories")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM categories WHERE parent_id = :id")
    suspend fun childCount(id: String): Int

    /** Distinct items linked to the category or to one of its sub-categories. */
    @Query(
        "SELECT COUNT(DISTINCT item_id) FROM item_categories WHERE category_id = :id " +
            "OR category_id IN (SELECT id FROM categories WHERE parent_id = :id)"
    )
    suspend fun linkedItemCount(id: String): Int

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
internal interface ItemCategoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(links: List<ItemCategoryEntity>)

    @Query("DELETE FROM item_categories WHERE item_id = :itemId")
    suspend fun deleteForItem(itemId: String)

    @Transaction
    suspend fun replace(itemId: String, links: List<ItemCategoryEntity>) {
        deleteForItem(itemId)
        insert(links)
    }

    @Query("SELECT category_id FROM item_categories WHERE item_id = :itemId")
    suspend fun categoryIds(itemId: String): List<String>

    @Query("SELECT DISTINCT item_id FROM item_categories")
    suspend fun allItemIds(): List<String>

    @Query("DELETE FROM item_categories")
    suspend fun deleteAll()
}
