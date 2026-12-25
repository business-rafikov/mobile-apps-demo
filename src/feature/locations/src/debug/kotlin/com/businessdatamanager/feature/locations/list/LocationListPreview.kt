package com.businessdatamanager.feature.locations.list

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import java.time.Instant

@ScreenPreviews
@Composable
internal fun LocationListPreview() = BusinessDataManagerTheme {
    LocationListScreen(
        title = stringResource(R.string.home_section_locations),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = LocationListState(listOf(Location("1", "North yard", Instant.EPOCH, Instant.EPOCH)), 1),
        filter = "",
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )
}
