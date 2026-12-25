package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.CategoryEntity
import com.businessdatamanager.core.data.db.ItemCategoryEntity
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * The two-level category tree for domain items (`claude/data/common-db.md`, `categories`).
 *
 * @throws CategoryDepthException from [create] and [move] when the tree would get more than two levels
 */
class CategoryService internal constructor(private val source: CommonDatabaseSource) {
    /** @param parentId a top-level category, or `null` for a new top-level category */
    suspend fun create(name: String, parentId: String? = null, id: String = Validation.newId()): Category {
        Validation.requireUuid(id, "id")
        requireParent(id, parentId)
        val entity = CategoryEntity(id, parentId, Validation.text(name, Validation.MAX_NAME, "name"))
        source.database().categories().insert(entity)
        return entity.toModel()
    }

    suspend fun rename(id: String, name: String) {
        val dao = source.database().categories()
        val current = requireNotNull(dao.byId(id)) { "unknown category" }
        dao.update(current.copy(name = Validation.text(name, Validation.MAX_NAME, "name")))
    }

    /** Moves the category under [parentId] (`null` = top level). A category with sub-categories stays top level. */
    suspend fun move(id: String, parentId: String?) {
        val dao = source.database().categories()
        val current = requireNotNull(dao.byId(id)) { "unknown category" }
        requireParent(id, parentId)
        if (parentId != null && dao.childCount(id) > 0) throw CategoryDepthException()
        dao.update(current.copy(parentId = parentId))
    }

    suspend fun get(id: String): Category? = source.database().categories().byId(id)?.toModel()

    /** Unsorted: the UI sorts with the locale collator. */
    fun observeAll(): Flow<List<Category>> = flow {
        source.database().categories().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    /** What [delete] would also remove; the UI warns when items are linked (`claude/data/common-db.md`). */
    suspend fun deletionImpact(id: String): CategoryDeletionImpact {
        val dao = source.database().categories()
        return CategoryDeletionImpact(subcategories = dao.childCount(id), linkedItems = dao.linkedItemCount(id))
    }

    /** Deletes the category, its sub-categories and their item links; the items stay. */
    suspend fun delete(id: String) = source.database().categories().delete(id)

    suspend fun deleteAll() = source.database().categories().deleteAll()

    private suspend fun requireParent(id: String, parentId: String?) {
        if (parentId == null) return
        val parent = source.database().categories().byId(parentId)
        require(parent != null) { "unknown parent" }
        if (parentId == id || parent.parentId != null) throw CategoryDepthException()
    }

    private fun CategoryEntity.toModel() = Category(id, parentId, name)
}

/** Which categories each domain item belongs to (`claude/data/common-db.md`, `item_categories`). */
class ItemCategoryService internal constructor(private val source: CommonDatabaseSource) {
    /** Replaces the item's categories in one transaction. */
    suspend fun setCategories(itemId: RecordId, categoryIds: Set<String>) {
        val categories = source.database().categories()
        categoryIds.forEach { require(categories.byId(it) != null) { "unknown category" } }
        source.database().itemCategories()
            .replace(itemId.value, categoryIds.map { ItemCategoryEntity(itemId.value, it) })
    }

    suspend fun categoriesOf(itemId: RecordId): Set<String> =
        source.database().itemCategories().categoryIds(itemId.value).toSet()

    /** After the domain deleted items (`claude/main/branches.md`). */
    suspend fun deleteForItems(itemIds: Set<RecordId>) {
        val dao = source.database().itemCategories()
        itemIds.forEach { dao.deleteForItem(it.value) }
    }

    suspend fun deleteAll() = source.database().itemCategories().deleteAll()

    internal suspend fun itemIds(): Set<String> = source.database().itemCategories().allItemIds().toSet()
}
