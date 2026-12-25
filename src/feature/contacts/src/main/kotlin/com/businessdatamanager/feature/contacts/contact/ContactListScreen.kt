package com.businessdatamanager.feature.contacts.contact

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.section.SectionList
import com.businessdatamanager.core.ui.section.SectionListCallbacks
import com.businessdatamanager.core.ui.section.SectionListContent
import com.businessdatamanager.core.ui.section.SectionListTexts
import com.businessdatamanager.core.ui.section.SectionNavigation

/**
 * The Contacts section's list (`claude/features/contacts.md`; `claude/main/ui.md`, *Section lists*): Filter and Add
 * new, then the contacts with their phone numbers and groups. A tap opens the contact's form.
 *
 * @param phoneText formats a stored E.164 number for display; the list keeps it left-to-right in every layout
 */
@Composable
internal fun ContactListScreen(
    title: String,
    navigation: SectionNavigation,
    state: ContactListState,
    filter: String,
    phoneText: (String) -> String,
    onFilterChange: (String) -> Unit,
    onAddNew: () -> Unit,
    onExport: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    SectionList(
        texts = SectionListTexts(
            title,
            emptyTitle = stringResource(R.string.contacts_empty_title),
            noMatch = stringResource(R.string.contacts_no_match),
            emptyBody = stringResource(R.string.contacts_empty_body)
        ),
        navigation = navigation,
        content = SectionListContent(state.rows, state.total, key = { it.contact.id }),
        filter = filter,
        callbacks = SectionListCallbacks(onFilterChange, onAddNew, onExport),
        modifier = modifier
    ) { row ->
        val details = listOfNotNull(row.contact.phone?.let { ltr(phoneText(it)) }) +
            listOfNotNull(row.groupNames.joinToString(", ").ifEmpty { null })
        ListItem(
            modifier = Modifier.clickable { onOpen(row.contact.id) },
            headlineContent = { Text(row.contact.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = details.takeIf { it.isNotEmpty() }?.let { { Text(it.joinToString("\n")) } }
        )
    }
}

/** A phone number kept left-to-right inside right-to-left text (`claude/main/localization.md` §6). */
internal fun ltr(text: String) = "\u2066$text\u2069"
