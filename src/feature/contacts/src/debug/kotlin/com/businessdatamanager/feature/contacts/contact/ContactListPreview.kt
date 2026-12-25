package com.businessdatamanager.feature.contacts.contact

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import java.time.Instant

@ScreenPreviews
@Composable
internal fun ContactListPreview() = BusinessDataManagerTheme {
    val contact = Contact("1", "Anna Example", "+15555550123", emptyMap(), Instant.EPOCH, Instant.EPOCH)
    ContactListScreen(
        title = stringResource(R.string.home_section_contacts),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = ContactListState(listOf(ContactRow(contact, listOf("Customers"))), 1),
        filter = "",
        phoneText = { it },
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )
}
