package com.businessdatamanager.feature.locations.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.ItemChoice
import com.businessdatamanager.core.forms.ItemChoiceField
import com.businessdatamanager.core.forms.RecordFormActions
import com.businessdatamanager.core.forms.RecordFormMessages
import com.businessdatamanager.core.forms.RecordFormState
import com.businessdatamanager.core.forms.ReturnedContact
import com.businessdatamanager.core.forms.actions
import com.businessdatamanager.core.forms.categoryChoice
import com.businessdatamanager.core.forms.contactChoice
import com.businessdatamanager.core.forms.mediaState
import com.businessdatamanager.core.forms.rememberAttachmentLaunchers
import com.businessdatamanager.core.forms.taskChoice
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.media.MediaActions
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.locations.LocationFields
import com.businessdatamanager.feature.locations.form.CoordinatesControl
import com.businessdatamanager.feature.locations.form.LocationFormContent
import com.businessdatamanager.feature.locations.form.LocationFormScreen
import com.businessdatamanager.feature.locations.form.LocationFormViewModel
import com.businessdatamanager.feature.locations.form.rememberPositionAccess
import com.businessdatamanager.feature.locations.list.LocationListScreen
import com.businessdatamanager.feature.locations.list.LocationListViewModel
import kotlinx.serialization.Serializable

/** The Locations section's list (`claude/main/ui.md`, *Section lists*). */
@Serializable
data object LocationsRoute

/** The form of a location: empty for a new one, or the location [recordId] (the view model's argument). */
@Serializable
data class LocationFormRoute(val recordId: String? = null)

/** The displayed names of the sections the Locations screens show. */
class LocationTitles(
    @param:StringRes val locations: Int,
    @param:StringRes val items: Int,
    @param:StringRes val tasks: Int,
    @param:StringRes val contacts: Int,
    @param:StringRes val categories: Int
)

/**
 * The Locations section (`claude/features/locations.md`).
 *
 * @param onOpen opens the form of a location (`null` = a new one)
 * @param onExport opens the export screen
 * @param createContact opens the contact form from the contact selection list
 */
fun NavGraphBuilder.locationsScreens(
    titles: LocationTitles,
    navigation: SectionNavigation,
    onOpen: (String?) -> Unit,
    onExport: () -> Unit,
    createContact: CreateContact
) {
    composable<LocationsRoute> { LocationList(hiltViewModel(), titles, navigation, onOpen, onExport) }
    composable<LocationFormRoute> { entry ->
        val viewModel: LocationFormViewModel = hiltViewModel()
        ReturnedContact(entry, viewModel::onContactReturned)
        LocationForm(viewModel, titles, navigation, createContact)
    }
}

@Composable
private fun LocationList(
    viewModel: LocationListViewModel,
    titles: LocationTitles,
    navigation: SectionNavigation,
    onOpen: (String?) -> Unit,
    onExport: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val locale = formattingLocale()
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    LocationListScreen(
        title = stringResource(titles.locations),
        navigation = navigation,
        state = state,
        filter = filter,
        onFilterChange = viewModel::onFilterChange,
        onAddNew = { onOpen(null) },
        onExport = {
            viewModel.export(titles)
            onExport()
        },
        onOpen = onOpen
    )
}

@Composable
private fun LocationForm(
    viewModel: LocationFormViewModel,
    titles: LocationTitles,
    navigation: SectionNavigation,
    createContact: CreateContact
) {
    val state by viewModel.state.collectAsState()
    val savedTitle by viewModel.savedTitle.collectAsState()
    val measurement by viewModel.reading.measurement.collectAsState()
    val locale = formattingLocale()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(locale) { viewModel.setLocale(locale) }
    RecordFormMessages(viewModel, snackbar, onClose = navigation.onBack)
    LaunchedEffect(viewModel) {
        viewModel.positionFailures.collect { snackbar.showSnackbar(resources.getString(R.string.locations_failed)) }
    }
    val launchers = rememberAttachmentLaunchers(viewModel.attachments)
    val access = rememberPositionAccess(viewModel.positions, viewModel.reading)
    LocationFormScreen(
        title = if (state.isNew) stringResource(R.string.locations_new_title) else savedTitle.orEmpty(),
        navigation = navigation,
        state = state,
        actions = viewModel.formActions(),
        content = formContent(
            viewModel = viewModel,
            state = state,
            titles = titles,
            media = launchers.actions,
            coordinates = CoordinatesControl(
                measurement = measurement,
                onGet = access.ask,
                onStop = viewModel.reading::finish,
                onRemove = viewModel::removeCoordinates
            ),
            createContact = createContact
        ),
        snackbar = snackbar
    )
    launchers.Dialogs()
    access.Dialogs()
}

/** The common actions, with Save ending a running measurement first. */
private fun LocationFormViewModel.formActions(): RecordFormActions = actions().let {
    RecordFormActions(
        onInputChange = it.onInputChange,
        onBlur = it.onBlur,
        onListChange = it.onListChange,
        onResumable = it.onResumable,
        onSave = ::finishAndSave,
        onDiscard = it.onDiscard,
        onDelete = it.onDelete,
        onCancelDelete = it.onCancelDelete,
        onConfirmDelete = it.onConfirmDelete
    )
}

@Composable
private fun formContent(
    viewModel: LocationFormViewModel,
    state: RecordFormState,
    titles: LocationTitles,
    media: MediaActions,
    coordinates: CoordinatesControl,
    createContact: CreateContact
): LocationFormContent {
    val currency by viewModel.currency.collectAsState()
    val fold by viewModel.foldDiacritics.collectAsState()
    val contacts by viewModel.contacts.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val itemChoice = ItemChoice(stringResource(titles.items), viewModel.items, viewModel.phones, currency, fold)
    return LocationFormContent(
        reader = viewModel.reader,
        contacts = contactChoice(stringResource(titles.contacts), contacts, fold, viewModel.phones),
        tasks = taskChoice(stringResource(titles.tasks), tasks, fold),
        categories = categoryChoice(stringResource(titles.categories), categories, fold),
        media = FormMedia(viewModel.attachments.mediaState(), media) { id ->
            viewModel.attachments.editor.thumbnail(id)?.asImageBitmap()
        },
        coordinates = coordinates,
        createContact = CreateContact { name, fromPhone ->
            viewModel.awaitContact(LocationFields.CONTACTS, single = false)
            createContact.open(name, fromPhone)
        },
        items = { enabled ->
            ItemChoiceField(itemChoice, state.ids(LocationFields.ITEMS), enabled) {
                viewModel.onListChange(LocationFields.ITEMS, it)
            }
        }
    )
}
