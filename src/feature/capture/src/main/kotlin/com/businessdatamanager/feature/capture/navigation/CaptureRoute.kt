package com.businessdatamanager.feature.capture.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.forms.CreateContact
import com.businessdatamanager.core.forms.ReturnedContact
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.capture.CaptureRouteScreen
import com.businessdatamanager.feature.capture.CaptureViewModel
import com.businessdatamanager.feature.capture.RelatedTitles
import kotlinx.serialization.Serializable

/**
 * The update form of an item (`claude/main/ui.md`, *Section lists*): empty for a new item, or the item [recordId].
 * The property names are the view model's navigation arguments.
 *
 * @property closeAfterSave a new item's form closes after Save (opened by Add new of the Items list); from New item on
 *   the main page it starts fresh for the next item. An existing item's form always closes.
 */
@Serializable
data class CaptureRoute(val recordId: String? = null, val closeAfterSave: Boolean = false)

/**
 * @param newTitle the displayed name of a new item's form
 * @param itemsTitle the displayed name of the Items section, the title of an existing item without a headline
 * @param categoriesTitle the displayed name of the Categories section, the label of the item's categories
 * @param contactsTitle the displayed name of the Contacts section, the label of the item's related contacts
 * @param onSavedAndClosed closes the form after Save, when it does not start fresh
 * @param createContact opens the contact form from the contacts list
 */
fun NavGraphBuilder.captureScreen(
    @StringRes newTitle: Int,
    @StringRes itemsTitle: Int,
    @StringRes categoriesTitle: Int,
    @StringRes contactsTitle: Int,
    navigation: SectionNavigation,
    onSavedAndClosed: () -> Unit,
    createContact: CreateContact
) {
    composable<CaptureRoute> { entry ->
        val viewModel: CaptureViewModel = hiltViewModel()
        ReturnedContact(entry, viewModel::onContactReturned)
        CaptureRouteScreen(
            viewModel = viewModel,
            newTitle = stringResource(newTitle),
            itemsTitle = stringResource(itemsTitle),
            relatedTitles = RelatedTitles(stringResource(categoriesTitle), stringResource(contactsTitle)),
            createContact = createContact,
            navigation = navigation,
            onSavedAndClosed = onSavedAndClosed
        )
    }
}
