package com.businessdatamanager.feature.categories

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryDeletionImpact
import com.businessdatamanager.core.data.CategoryNode
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeExports
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.feature.categories.form.CategoryFormEvent
import com.businessdatamanager.feature.categories.form.CategoryFormViewModel
import com.businessdatamanager.feature.categories.form.NameError
import com.businessdatamanager.feature.categories.list.CategoryListViewModel
import java.util.Locale
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The Categories list and form (claude/features/categories.md). */
@RunWith(RobolectricTestRunner::class)
class CategoryViewModelsTest {
    private val store = FakeCategoryStore(SAWS, TOOLS, BREAD, DRILLS, FOOD)
    private val diagnostics = FakeDiagnostics()
    private val exports = FakeExports()
    private val settings = FakeSettings()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun list(saved: SavedStateHandle = SavedStateHandle()) =
        CategoryListViewModel(store, settings, CategoryExport(exports), saved).also {
            it.setLocale(Locale.ENGLISH)
            MainScope().launch { it.state.collect {} }
            idle()
        }

    @Test
    fun theExportNamesTheParent() = runBlocking {
        val parent = Category("00000000-0000-0000-0000-000000000001", null, "Tools")
        val child = Category("00000000-0000-0000-0000-000000000002", parent.id, "Saws")
        CategoryExport(exports).prepare(1, listOf(CategoryNode(parent, null), CategoryNode(child, parent)))
        val (first, second) = exports.rows()
        assertEquals(mapOf("name" to ExportCell.Text("Tools")), first)
        assertEquals(mapOf("name" to ExportCell.Text("Saws"), "parent" to ExportCell.Text("Tools")), second)
    }

    private fun form(id: String? = null) = CategoryFormViewModel(
        store,
        diagnostics,
        settings,
        SavedStateHandle(id?.let { mapOf(CategoryFormViewModel.ARG_CATEGORY_ID to it) }.orEmpty())
    ).also { idle() }

    private fun events(vm: CategoryFormViewModel) = mutableListOf<CategoryFormEvent>().also { list ->
        MainScope().launch { vm.events.collect { list += it } }
    }

    @Test
    fun theListShowsTheSortedTree() {
        val names = list().state.value.rows?.map { it.category.name }

        assertEquals(listOf("Food", "Bread", "Tools", "Drills", "Saws"), names)
    }

    @Test
    fun theFilterKeepsTheParentOfAMatchAndTheChildrenOfAMatchingParent() {
        val vm = list()

        vm.onFilterChange("saw")
        idle()
        assertEquals(listOf("Tools", "Saws"), vm.state.value.rows?.map { it.category.name })

        vm.onFilterChange("FOOD")
        idle()
        assertEquals(listOf("Food", "Bread"), vm.state.value.rows?.map { it.category.name })
    }

    @Test
    fun aNewCategoryIsSavedUnderTheChosenParent() {
        val vm = form()
        val events = events(vm)
        vm.onNameChange("  Hammers ")
        vm.onParentChange(TOOLS.id)

        vm.save()
        idle()

        assertEquals(TOOLS.id, store.all.value.single { it.name == "Hammers" }.parentId)
        assertEquals(listOf(CategoryFormEvent.CLOSE), events)
    }

    @Test
    fun anEmptyOrTooLongNameIsNotSaved() {
        val vm = form()
        vm.save()
        assertEquals(NameError.REQUIRED, vm.state.value.nameError)
        assertTrue(vm.state.value.showNameError)

        vm.onNameChange("x".repeat(101))
        assertEquals(NameError.TOO_LONG, vm.state.value.nameError)
        assertEquals(5, store.all.value.size)
    }

    @Test
    fun aCategoryWithSubCategoriesStaysAtTheTopLevel() {
        val vm = form(TOOLS.id)
        assertTrue(vm.state.value.hasChildren)
        assertEquals(listOf("Food"), vm.parents.value.map { it.name })

        vm.onParentChange(FOOD.id)

        assertNull(vm.state.value.parentId)
    }

    @Test
    fun anEditRenamesAndMoves() {
        val vm = form(SAWS.id)
        assertEquals("Saws", vm.state.value.name)
        vm.onNameChange("Hand saws")
        vm.onParentChange(FOOD.id)

        vm.save()
        idle()

        assertEquals(com.businessdatamanager.core.data.Category("saws", "food", "Hand saws"), store.all.value[0])
    }

    @Test
    fun deleteAsksWithTheImpactAndCloses() {
        store.linkedItems = 3
        val vm = form(TOOLS.id)
        val events = events(vm)

        vm.requestDelete()
        idle()
        assertEquals(CategoryDeletionImpact(subcategories = 2, linkedItems = 3), vm.state.value.deletion)

        vm.confirmDelete()
        idle()
        assertEquals(setOf("Food", "Bread"), store.all.value.map { it.name }.toSet())
        assertEquals(listOf(CategoryFormEvent.CLOSE), events)
    }

    @Test
    fun aFailedSaveKeepsTheEntries() {
        store.failing = true
        val vm = form()
        val events = events(vm)
        vm.onNameChange("Hammers")

        vm.save()
        idle()

        assertEquals(listOf(CategoryFormEvent.SAVE_FAILED), events)
        assertEquals("Hammers", vm.state.value.name)
        assertTrue(vm.state.value.dirty)
        assertFalse(vm.state.value.saving)
        assertEquals(listOf("categories.save_failed"), diagnostics.codes)
    }

    @Test
    fun aMissingCategoryIsReported() {
        assertTrue(form("gone").state.value.missing)
    }
}
