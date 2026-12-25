package com.businessdatamanager.feature.categories.list

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.asTree
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme

@ScreenPreviews
@Composable
internal fun CategoryListPreview() = BusinessDataManagerTheme {
    val tree = listOf(Category("1", null, "Tools"), Category("2", "1", "Saws")).asTree(naturalOrder())
    CategoryListScreen(
        title = stringResource(R.string.home_section_categories),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = CategoryListState(tree, tree.size),
        filter = "",
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )
}
