package com.businessdatamanager.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryNodeTest {
    @Test
    fun topLevelCategoriesAreFollowedByTheirSortedChildren() {
        val tools = Category("t", null, "Tools")
        val food = Category("f", null, "Food")
        val saws = Category("s", "t", "Saws")
        val drills = Category("d", "t", "Drills")
        val bread = Category("b", "f", "Bread")

        val tree = listOf(saws, tools, bread, drills, food).asTree(naturalOrder())

        assertEquals(listOf(food, bread, tools, drills, saws), tree.map { it.category })
        assertEquals(listOf(null, food, null, tools, tools), tree.map { it.parent })
    }

    @Test
    fun anOrphanedSubCategoryIsListedAtTheTopLevel() {
        val orphan = Category("o", "gone", "Orphan")

        assertEquals(listOf(CategoryNode(orphan, null)), listOf(orphan).asTree(naturalOrder()))
    }
}
