package com.businessdatamanager.feature.categories

import android.database.SQLException
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryDeletionImpact
import kotlinx.coroutines.flow.MutableStateFlow

/** Categories in memory, with the two-level rule of the service; [failing] makes writes fail. */
internal class FakeCategoryStore(vararg initial: Category) : CategoryStore {
    val all = MutableStateFlow(initial.toList())
    var failing = false
    var linkedItems = 0

    override fun observeAll() = all

    override suspend fun get(id: String) = all.value.firstOrNull { it.id == id }

    override suspend fun create(name: String, parentId: String?) {
        if (failing) throw SQLException("disk full")
        all.value = all.value + Category("id${all.value.size}", parentId, name)
    }

    override suspend fun update(id: String, name: String, parentId: String?) {
        if (failing) throw SQLException("disk full")
        all.value = all.value.map { if (it.id == id) Category(id, parentId, name) else it }
    }

    override suspend fun deletionImpact(id: String) =
        CategoryDeletionImpact(all.value.count { it.parentId == id }, linkedItems)

    override suspend fun delete(id: String) {
        if (failing) throw SQLException("disk full")
        all.value = all.value.filterNot { it.id == id || it.parentId == id }
    }
}

internal val TOOLS = Category("tools", null, "Tools")
internal val SAWS = Category("saws", "tools", "Saws")
internal val DRILLS = Category("drills", "tools", "Drills")
internal val FOOD = Category("food", null, "Food")
internal val BREAD = Category("bread", "food", "Bread")
