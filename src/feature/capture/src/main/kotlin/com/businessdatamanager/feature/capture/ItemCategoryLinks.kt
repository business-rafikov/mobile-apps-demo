package com.businessdatamanager.feature.capture

import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryService
import com.businessdatamanager.core.data.ItemCategoryService
import com.businessdatamanager.core.model.record.RecordId
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** The categories an item can belong to, and its links (`claude/data/common-db.md`, `item_categories`). */
internal interface ItemCategoryLinks {
    fun categories(): Flow<List<Category>>

    suspend fun categoriesOf(itemId: String): Set<String>

    /** Replaces the item's categories; categories deleted meanwhile are left out. */
    suspend fun set(itemId: String, categoryIds: Set<String>)
}

internal class ServiceItemCategoryLinks @Inject constructor(
    private val categories: CategoryService,
    private val links: ItemCategoryService
) : ItemCategoryLinks {
    override fun categories() = categories.observeAll()

    override suspend fun categoriesOf(itemId: String) = links.categoriesOf(RecordId(itemId))

    override suspend fun set(itemId: String, categoryIds: Set<String>) {
        val existing = categories.observeAll().first().map { it.id }.toSet()
        links.setCategories(RecordId(itemId), categoryIds intersect existing)
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ItemCategoryModule {
    @Binds
    fun bindItemCategoryLinks(links: ServiceItemCategoryLinks): ItemCategoryLinks
}
