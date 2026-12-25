package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val categories by lazy { data.categories }
    private val links by lazy { data.itemCategories }

    @After
    fun tearDown() = data.close()

    @Test(expected = CategoryDepthException::class)
    fun atMostTwoLevels() = runBlocking {
        val top = categories.create("Tools")
        val sub = categories.create("Hammers", parentId = top.id)
        categories.create("Claw hammers", parentId = sub.id)
        Unit
    }

    @Test(expected = CategoryDepthException::class)
    fun aCategoryWithChildrenStaysTopLevel() = runBlocking {
        val tools = categories.create("Tools")
        categories.create("Hammers", parentId = tools.id)
        val garden = categories.create("Garden")
        categories.move(tools.id, garden.id)
    }

    @Test
    fun itemsBelongToSeveralCategories() = runBlocking {
        val item = RecordId.random()
        val a = categories.create("A")
        val b = categories.create("B")

        links.setCategories(item, setOf(a.id, b.id))

        assertEquals(setOf(a.id, b.id), links.categoriesOf(item))
        assertEquals(1, categories.deletionImpact(a.id).linkedItems)
        assertEquals(setOf(item.value), links.itemIds())
        links.setCategories(item, setOf(b.id))
        assertEquals(setOf(b.id), links.categoriesOf(item))
    }

    @Test
    fun deletionImpactCountsSubCategoriesAndLinkedItems() = runBlocking {
        val top = categories.create("Tools")
        val sub = categories.create("Hammers", parentId = top.id)
        val (one, two) = RecordId.random() to RecordId.random()
        links.setCategories(one, setOf(top.id, sub.id))
        links.setCategories(two, setOf(sub.id))

        assertEquals(CategoryDeletionImpact(subcategories = 1, linkedItems = 2), categories.deletionImpact(top.id))
        assertEquals(CategoryDeletionImpact(subcategories = 0, linkedItems = 0), categories.deletionImpact("x"))
    }

    @Test
    fun deleteCascadesToSubCategoriesAndLinksButKeepsItems() = runBlocking {
        val top = categories.create("Tools")
        val sub = categories.create("Hammers", parentId = top.id)
        val item = RecordId.random()
        links.setCategories(item, setOf(sub.id))

        categories.delete(top.id)

        assertNull(categories.get(sub.id))
        assertTrue(links.categoriesOf(item).isEmpty())
        assertFalse(links.itemIds().contains(item.value))
    }
}
