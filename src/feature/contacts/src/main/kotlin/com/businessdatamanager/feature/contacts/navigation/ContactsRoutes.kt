package com.businessdatamanager.feature.contacts.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.contacts.contact.ContactListScreen
import com.businessdatamanager.feature.contacts.contact.ContactListViewModel
import com.businessdatamanager.feature.contacts.group.GroupFormActions
import com.businessdatamanager.feature.contacts.group.GroupFormEvent
import com.businessdatamanager.feature.contacts.group.GroupFormScreen
import com.businessdatamanager.feature.contacts.group.GroupFormViewModel
import com.businessdatamanager.feature.contacts.group.GroupListScreen
import com.businessdatamanager.feature.contacts.group.GroupListViewModel
import kotlinx.serialization.Serializable

/** The Contacts section's list (`claude/main/ui.md`, *Section lists*). */
@Serializable
data object ContactsRoute

/**
 * The form of a contact: empty for a new one, or the contact [contactId]. [pickedName] and [pickedPhone] carry a phone
 * contact that was picked again for an existing contact (the view model's arguments). A new contact created from a
 * selection list ([returnsContact]) starts with [pickedName], or with the system contacts picker open ([fromPhone]).
 */
@Serializable
data class ContactFormRoute(
    val contactId: String? = null,
    val pickedName: String? = null,
    val pickedPhone: String? = null,
    val fromPhone: Boolean = false,
    val returnsContact: Boolean = false
)

/** The Groups section's list. */
@Serializable
data object GroupsRoute

/** The form of a group: empty for a new one, or the group [groupId]. */
@Serializable
data class GroupFormRoute(val groupId: String? = null)

/** What the Contacts and Groups screens open. */
class ContactsNavigation(
    val section: SectionNavigation,
    /** The form of a contact (`null` = a new one). */
    val openContact: (String?) -> Unit,
    /** An existing contact's form instead of the current one, offering the picked name and number. */
    val openCopiedContact: (contactId: String, name: String, phone: String?) -> Unit,
    /** The form of a group (`null` = a new one). */
    val openGroup: (String?) -> Unit,
    /** The export screen. */
    val openExport: () -> Unit,
    /** Hands a contact created from a selection list to the form that asked for it, before the contact form closes. */
    val returnContact: (contactId: String) -> Unit
)

/**
 * The Contacts and Groups sections (`claude/features/contacts.md`).
 *
 * @param contactsTitle the displayed name of the Contacts section
 * @param groupsTitle the displayed name of the Groups section, also the label of a contact's groups
 */
fun NavGraphBuilder.contactsScreens(
    @StringRes contactsTitle: Int,
    @StringRes groupsTitle: Int,
    navigation: ContactsNavigation
) {
    composable<ContactsRoute> {
        val viewModel: ContactListViewModel = hiltViewModel()
        val state by viewModel.state.collectAsState()
        val filter by viewModel.filter.collectAsState()
        val locale = formattingLocale()
        LaunchedEffect(locale) { viewModel.setLocale(locale) }
        ContactListScreen(
            title = stringResource(contactsTitle),
            navigation = navigation.section,
            state = state,
            filter = filter,
            phoneText = viewModel.phones::formatInternational,
            onFilterChange = viewModel::onFilterChange,
            onAddNew = { navigation.openContact(null) },
            onExport = {
                viewModel.export(contactsTitle, groupsTitle)
                navigation.openExport()
            },
            onOpen = navigation.openContact
        )
    }
    composable<ContactFormRoute> { ContactFormRouteScreen(hiltViewModel(), stringResource(groupsTitle), navigation) }
    composable<GroupsRoute> {
        val viewModel: GroupListViewModel = hiltViewModel()
        val state by viewModel.state.collectAsState()
        val filter by viewModel.filter.collectAsState()
        val locale = formattingLocale()
        LaunchedEffect(locale) { viewModel.setLocale(locale) }
        GroupListScreen(
            title = stringResource(groupsTitle),
            navigation = navigation.section,
            state = state,
            filter = filter,
            onFilterChange = viewModel::onFilterChange,
            onAddNew = { navigation.openGroup(null) },
            onExport = {
                viewModel.export(groupsTitle, contactsTitle)
                navigation.openExport()
            },
            onOpen = navigation.openGroup
        )
    }
    composable<GroupFormRoute> { GroupForm(hiltViewModel(), navigation.section) }
}

@Composable
private fun GroupForm(viewModel: GroupFormViewModel, navigation: SectionNavigation) {
    val state by viewModel.state.collectAsState()
    val savedName by viewModel.savedName.collectAsState()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                GroupFormEvent.CLOSE -> navigation.onBack()

                GroupFormEvent.SAVE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.contacts_group_save_failed))

                GroupFormEvent.STORAGE_FULL ->
                    snackbar.showSnackbar(resources.getString(R.string.errors_storage_full))

                GroupFormEvent.DELETE_FAILED ->
                    snackbar.showSnackbar(resources.getString(R.string.records_delete_failed))
            }
        }
    }
    GroupFormScreen(
        title = if (viewModel.groupId == null) {
            stringResource(R.string.contacts_group_new_title)
        } else {
            savedName.orEmpty()
        },
        navigation = navigation,
        state = state,
        actions = GroupFormActions(
            onNameChange = viewModel::onNameChange,
            onNameBlur = viewModel::onNameBlur,
            onTypeChange = viewModel::onTypeChange,
            onSave = viewModel::save,
            onDelete = if (viewModel.groupId == null) null else viewModel::requestDelete,
            onCancelDelete = viewModel::cancelDelete,
            onConfirmDelete = viewModel::confirmDelete
        ),
        snackbar = snackbar
    )
}
