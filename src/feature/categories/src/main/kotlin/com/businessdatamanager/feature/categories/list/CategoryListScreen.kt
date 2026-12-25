package com.businessdatamanager.feature.categories.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.CategoryNode
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.section.SectionList
import com.businessdatamanager.core.ui.section.SectionListCallbacks
import com.businessdatamanager.core.ui.section.SectionListContent
import com.businessdatamanager.core.ui.section.SectionListTexts
import com.businessdatamanager.core.ui.section.SectionNavigation

/**
 * The Categories section's list (`claude/features/categories.md`; `claude/main/ui.md`, *Section lists*): Filter and
 * Add new, the name filter while Filter is on or it has text, then the tree with sub-categories indented under their
 * parents. A tap opens the category's form.
 */
@Composable
internal fun CategoryListScreen(
    title: String,
    navigation: SectionNavigation,
    state: CategoryListState,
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
            emptyTitle = stringResource(R.string.categories_empty_title),
            noMatch = stringResource(R.string.categories_no_match),
            emptyBody = stringResource(R.string.categories_empty_body)
        ),
        navigation = navigation,
        content = SectionListContent(state.rows, state.total, key = { it.category.id }),
        filter = filter,
        callbacks = SectionListCallbacks(onFilterChange, onAddNew, onExport),
        modifier = modifier,
        noMatchMessage = { NoMatch(onClear = { onFilterChange("") }) }
    ) { CategoryRow(it, onOpen) }
}

@Composable
private fun CategoryRow(node: CategoryNode, onOpen: (String) -> Unit) = ListItem(
    modifier = Modifier
        .clickable { onOpen(node.category.id) }
        .padding(start = if (node.isTopLevel) 0.dp else SUB_CATEGORY_INDENT),
    headlineContent = {
        Text(node.category.name, fontWeight = if (node.isTopLevel) FontWeight.SemiBold else FontWeight.Normal)
    }
)

@Composable
private fun NoMatch(onClear: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.categories_no_match), textAlign = TextAlign.Center)
            TextButton(onClick = onClear) { Text(stringResource(R.string.form_action_clear)) }
        }
    }
}

private val SUB_CATEGORY_INDENT = 32.dp
