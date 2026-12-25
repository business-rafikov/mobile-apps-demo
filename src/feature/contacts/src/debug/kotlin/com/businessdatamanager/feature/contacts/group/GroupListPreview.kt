package com.businessdatamanager.feature.contacts.group

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme

@ScreenPreviews
@Composable
internal fun GroupListPreview() = BusinessDataManagerTheme {
    GroupListScreen(
        title = stringResource(R.string.home_section_groups),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = GroupListState(listOf(GroupRow(Group("1", "Customers", GroupType.CUSTOMERS), 2)), 1),
        filter = "",
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )
}
