package com.businessdatamanager.feature.contacts.group

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.section.SectionList
import com.businessdatamanager.core.ui.section.SectionListCallbacks
import com.businessdatamanager.core.ui.section.SectionListContent
import com.businessdatamanager.core.ui.section.SectionListTexts
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.contacts.label

/**
 * The Groups section's list (`claude/features/contacts.md`, *Groups*): Filter and Add new, then the groups with their
 * types and numbers of members. A tap opens the group's form.
 */
@Composable
internal fun GroupListScreen(
    title: String,
    navigation: SectionNavigation,
    state: GroupListState,
    filter: String,
    onFilterChange: (String) -> Unit,
    onAddNew: () -> Unit,
    onExport: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    SectionList(
        texts = SectionListTexts(
            title,
            emptyTitle = stringResource(R.string.contacts_group_empty_title),
            noMatch = stringResource(R.string.contacts_group_no_match),
            emptyBody = stringResource(R.string.contacts_group_empty_body)
        ),
        navigation = navigation,
        content = SectionListContent(state.rows, state.total, key = { it.group.id }),
        filter = filter,
        callbacks = SectionListCallbacks(onFilterChange, onAddNew, onExport),
        modifier = modifier
    ) { row ->
        ListItem(
            modifier = Modifier.clickable { onOpen(row.group.id) },
            headlineContent = { Text(row.group.name) },
            supportingContent = {
                Text(
                    stringResource(row.group.type.label) + "\n" +
                        stringResource(R.string.contacts_group_members, row.members)
                )
            }
        )
    }
}
