package com.businessdatamanager.feature.categories.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.categories.form.CategoryFormActions
import com.businessdatamanager.feature.categories.form.CategoryFormEvent
import com.businessdatamanager.feature.categories.form.CategoryFormScreen
import com.businessdatamanager.feature.categories.form.CategoryFormViewModel
import com.businessdatamanager.feature.categories.list.CategoryListScreen
import com.businessdatamanager.feature.categories.list.CategoryListViewModel
import kotlinx.serialization.Serializable

/** The Categories section's list (`claude/main/ui.md`, *Section lists*). */
@Serializable
data object CategoriesRoute

/** The form of a category: empty for a new one, or the category [categoryId] (the view model's argument). */
@Serializable
data class CategoryFormRoute(val categoryId: String? = null)

/**
 * The Categories section: its list and the category form (`claude/features/categories.md`).
 *
 * @param title the displayed name of the Categories section
 * @param onOpen opens the form of a category (`null` = a new one)
 * @param onExport opens the export screen
 */
fun NavGraphBuilder.categoriesScreens(
    @StringRes title: Int,
    navigation: SectionNavigation,
    onOpen: (String?) -> Unit,
    onExport: () -> Unit
) {
    composable<CategoriesRoute> {
        val viewModel: CategoryListViewModel = hiltViewModel()
        val state by viewModel.state.collectAsState()
        val filter by viewModel.filter.collectAsState()
        val locale = formattingLocale()
        LaunchedEffect(locale) { viewModel.setLocale(locale) }
        CategoryListScreen(
            title = stringResource(title),
            navigation = navigation,
            state = state,
            filter = filter,
            onFilterChange = viewModel::onFilterChange,
            onAddNew = { onOpen(null) },
            onExport = {
                viewModel.export(title)
                onExport()
            },
            onOpen = onOpen
        )
    }
    composable<CategoryFormRoute> { CategoryForm(hiltViewModel(), navigation) }
}

@Composable
private fun CategoryForm(viewModel: CategoryFormViewModel, navigation: SectionNavigation) {
    val state by viewModel.state.collectAsState()
    val parents by viewModel.parents.collectAsState()
    val locale = formattingLocale()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val savedName by viewModel.savedName.collectAsState()
    val fold by viewModel.foldDiacritics.collectAsState()
    val search = remember(locale, fold) { TextSearch(locale, fold) }
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                CategoryFormEvent.CLOSE -> navigation.onBack()

                CategoryFormEvent.SAVE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.categories_save_failed))

                CategoryFormEvent.STORAGE_FULL ->
                    snackbar.showSnackbar(resources.getString(R.string.errors_storage_full))

                CategoryFormEvent.DELETE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.records_delete_failed))
            }
        }
    }
    CategoryFormScreen(
        title = if (viewModel.categoryId == null) {
            stringResource(R.string.categories_new_title)
        } else {
            savedName ?: stringResource(R.string.home_section_categories)
        },
        navigation = navigation,
        state = state,
        parents = parents,
        actions = CategoryFormActions(
            onNameChange = viewModel::onNameChange,
            onNameBlur = viewModel::onNameBlur,
            onParentChange = viewModel::onParentChange,
            onSave = viewModel::save,
            onDelete = if (viewModel.categoryId == null) null else viewModel::requestDelete,
            onCancelDelete = viewModel::cancelDelete,
            onConfirmDelete = viewModel::confirmDelete
        ),
        matches = search::matches,
        snackbar = snackbar
    )
}
