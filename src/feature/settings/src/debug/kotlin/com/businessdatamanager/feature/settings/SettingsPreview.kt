package com.businessdatamanager.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import java.util.Locale

@ScreenPreviews
@Composable
internal fun SettingsPreview() = BusinessDataManagerTheme {
    SettingsScreen(
        title = stringResource(R.string.home_section_settings),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        groups = listOf(SettingGroup("Sample", listOf(SettingEntry.Toggle("Sample setting", checked = true) {}))),
        search = TextSearch(Locale.ROOT, foldDiacritics = true),
        foldDiacritics = true
    )
}
