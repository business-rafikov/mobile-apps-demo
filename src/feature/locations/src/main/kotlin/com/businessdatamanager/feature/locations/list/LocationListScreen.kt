package com.businessdatamanager.feature.locations.list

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

/** The Locations section's list (`claude/features/locations.md`, *Location list*). A tap opens the location's form. */
@Composable
internal fun LocationListScreen(
    title: String,
    navigation: SectionNavigation,
    state: LocationListState,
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
            emptyTitle = stringResource(R.string.locations_empty_title),
            noMatch = stringResource(R.string.locations_no_match)
        ),
        navigation = navigation,
        content = SectionListContent(state.rows, state.total, key = { it.id }),
        filter = filter,
        callbacks = SectionListCallbacks(onFilterChange, onAddNew, onExport),
        modifier = modifier
    ) { location ->
        ListItem(
            modifier = Modifier.clickable { onOpen(location.id) },
            headlineContent = { Text(location.name) }
        )
    }
}
