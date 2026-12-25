package com.businessdatamanager.feature.categories

import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryDeletionImpact
import com.businessdatamanager.core.data.CategoryService
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** The categories as the Categories section uses them (`claude/data/common-db.md`, `categories`). */
internal interface CategoryStore {
    fun observeAll(): Flow<List<Category>>

    suspend fun get(id: String): Category?

    /** Creates the category under [parentId] (`null` = top level). */
    suspend fun create(name: String, parentId: String?)

    /** Renames the category and moves it under [parentId] (`null` = top level). */
    suspend fun update(id: String, name: String, parentId: String?)

    suspend fun deletionImpact(id: String): CategoryDeletionImpact

    suspend fun delete(id: String)
}

internal class ServiceCategoryStore @Inject constructor(private val categories: CategoryService) : CategoryStore {
    override fun observeAll() = categories.observeAll()

    override suspend fun get(id: String) = categories.get(id)

    override suspend fun create(name: String, parentId: String?) {
        categories.create(name, parentId)
    }

    override suspend fun update(id: String, name: String, parentId: String?) {
        categories.rename(id, name)
        categories.move(id, parentId)
    }

    override suspend fun deletionImpact(id: String) = categories.deletionImpact(id)

    override suspend fun delete(id: String) = categories.delete(id)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface CategoriesModule {
    @Binds
    fun bindCategoryStore(store: ServiceCategoryStore): CategoryStore
}
