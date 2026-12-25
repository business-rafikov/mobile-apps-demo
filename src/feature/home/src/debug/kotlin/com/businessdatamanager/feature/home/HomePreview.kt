package com.businessdatamanager.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.illustration
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme

@ScreenPreviews
@Composable
internal fun HomePreview() = BusinessDataManagerTheme {
    HomeScreen(
        title = "Sample app",
        newItemName = stringResource(R.string.home_action_new_item),
        sections = CommonSection.entries.map { SectionEntry(it.name, it.illustration.icon, it.isMain) {} },
        onNewItem = {}
    )
}
