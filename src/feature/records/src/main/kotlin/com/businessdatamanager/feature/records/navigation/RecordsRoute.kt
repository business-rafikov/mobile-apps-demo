package com.businessdatamanager.feature.records.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.paging.compose.collectAsLazyPagingItems
import com.businessdatamanager.core.forms.categoryChoice
import com.businessdatamanager.core.forms.contactChoice
import com.businessdatamanager.core.forms.locationChoice
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.records.list.FilterFormChoices
import com.businessdatamanager.feature.records.list.ItemFilterForm
import com.businessdatamanager.feature.records.list.ListActions
import com.businessdatamanager.feature.records.list.ListEvent
import com.businessdatamanager.feature.records.list.ListOptions
import com.businessdatamanager.feature.records.list.RecordListScreen
import com.businessdatamanager.feature.records.list.RecordListViewModel
import com.businessdatamanager.feature.records.list.SelectionActions
import kotlinx.serialization.Serializable

@Serializable
data object RecordsRoute

/**
 * The Items section's list (`claude/main/ui.md`, *Section lists*).
 *
 * @param title the displayed name of the Items section
 * @param onAddNew opens the empty form of a new item
 * @param onOpen opens the update form of the item with this ID
 * @param onExport opens the export screen
 */
fun NavGraphBuilder.recordsScreen(
    @StringRes title: Int,
    navigation: SectionNavigation,
    onAddNew: () -> Unit,
    onOpen: (String) -> Unit,
    onExport: () -> Unit
) {
    composable<RecordsRoute> {
        val viewModel: RecordListViewModel = hiltViewModel()
        val currency by viewModel.appCurrency.collectAsState()
        val controls by viewModel.controls.collectAsState()
        val selection by viewModel.selection.state.collectAsState()
        val locale = formattingLocale()
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(locale) { viewModel.setLocale(locale) }
        ListEvents(viewModel, snackbar, onExport)
        var filterForm by rememberSaveable { mutableStateOf(false) }
        val records = viewModel.pages.collectAsLazyPagingItems()
        if (filterForm) {
            ItemFilterForm(
                choices = filterFormChoices(viewModel),
                applied = controls.related,
                onApply = {
                    viewModel.onRelatedChange(it)
                    filterForm = false
                },
                onClose = { filterForm = false },
                onHome = navigation.onHome
            )
            return@composable
        }
        RecordListScreen(
            title = stringResource(title),
            navigation = navigation,
            records = records,
            listFields = viewModel.listFields,
            options = ListOptions(viewModel.hasSearch, viewModel.sortOptions, viewModel.filters),
            controls = controls,
            actions = ListActions(
                onSearchChange = viewModel::onSearchChange,
                onSortChange = viewModel::onSortChange,
                onFilterChange = viewModel::onFilterChange,
                onOpenFilterForm = { filterForm = true }
            ),
            onClearSearchAndFilters = viewModel::clearSearchAndFilters,
            phones = viewModel.phones,
            currency = currency,
            onAddNew = onAddNew,
            onExport = { viewModel.export(title) },
            onOpen = onOpen,
            selection = selection,
            selectionActions = SelectionActions(
                toggle = viewModel.selection::toggle,
                clear = viewModel.selection::clear,
                selectAll = viewModel::selectAll,
                requestDelete = viewModel.selection::requestDelete,
                cancelDelete = viewModel.selection::cancelDelete,
                confirmDelete = viewModel.selection::confirmDelete
            ),
            snackbar = snackbar
        )
    }
}

@Composable
private fun ListEvents(viewModel: RecordListViewModel, snackbar: SnackbarHostState, onExport: () -> Unit) {
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ListEvent.EXPORT_READY -> onExport()

                ListEvent.EXPORT_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.records_load_failed))

                ListEvent.DELETE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.records_delete_failed))
            }
        }
    }
}

@Composable
private fun filterFormChoices(viewModel: RecordListViewModel): FilterFormChoices {
    val contacts by viewModel.contacts.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val locations by viewModel.locations.collectAsState()
    val fold by viewModel.foldDiacritics.collectAsState()
    return FilterFormChoices(
        contacts = contactChoice(stringResource(R.string.home_section_contacts), contacts, fold, viewModel.phones),
        categories = categoryChoice(stringResource(R.string.home_section_categories), categories, fold),
        locations = locationChoice(stringResource(R.string.home_section_locations), locations, fold)
    )
}
