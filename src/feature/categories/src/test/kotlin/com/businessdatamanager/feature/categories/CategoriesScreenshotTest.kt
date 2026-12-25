package com.businessdatamanager.feature.categories

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.CategoryDeletionImpact
import com.businessdatamanager.core.data.asTree
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.categories.form.CategoryFormActions
import com.businessdatamanager.feature.categories.form.CategoryFormScreen
import com.businessdatamanager.feature.categories.form.CategoryFormState
import com.businessdatamanager.feature.categories.list.CategoryListScreen
import com.businessdatamanager.feature.categories.list.CategoryListState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Categories list and form (claude/dev/testing.md); the category names are generated samples. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class CategoriesScreenshotTest {
    private val capture = ScreenCapture("categories_")

    private val tree = listOf(TOOLS, SAWS, DRILLS, FOOD, BREAD).asTree(naturalOrder())

    @Test
    fun list() = capture("list") { List(CategoryListState(tree, tree.size)) }

    @Test
    fun listDark() = capture("list_dark", night = true) { List(CategoryListState(tree, tree.size)) }

    @Test
    fun listRtl() = capture("list_rtl", rtl = true) { List(CategoryListState(tree, tree.size)) }

    @Test
    fun listLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("list_$tag", rtl = tag == "ar") { List(CategoryListState(tree, tree.size)) }
    }

    @Test
    fun empty() = capture("empty") { List(CategoryListState(emptyList(), 0)) }

    @Test
    fun noMatch() = capture("no_match") { List(CategoryListState(emptyList(), tree.size), filter = "xyz") }

    @Test
    fun form() = capture("form") { Form(CategoryFormState(name = "Saws", parentId = TOOLS.id)) }

    @Test
    fun formLocked() = capture("form_locked") { Form(CategoryFormState(name = "Tools", hasChildren = true)) }

    @Test
    fun formError() = capture("form_error", fontScale = 2f) { Form(CategoryFormState(saveAttempted = true)) }

    @Test
    fun deleteDialog() = capture("delete") {
        Form(CategoryFormState(name = "Tools", deletion = CategoryDeletionImpact(subcategories = 2, linkedItems = 5)))
    }

    @Composable
    private fun List(state: CategoryListState, filter: String = "") = CategoryListScreen(
        title = stringResource(R.string.home_section_categories),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = state,
        filter = filter,
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )

    @Composable
    private fun Form(state: CategoryFormState) = CategoryFormScreen(
        title = state.name.ifEmpty { stringResource(R.string.categories_new_title) },
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = state,
        parents = listOf(FOOD, TOOLS),
        actions = CategoryFormActions({}, {}, {}, {}, {}, {}, {}),
        matches = { _, _ -> true }
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")
    }
}
