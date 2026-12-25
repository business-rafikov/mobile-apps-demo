package com.businessdatamanager.feature.records.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.ui.component.BusyButton
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.component.NextPageLoading
import com.businessdatamanager.core.ui.display.FieldValueText
import com.businessdatamanager.core.ui.form.FormEnvironment
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.ExportButton
import com.businessdatamanager.core.ui.section.SectionActionRow
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import java.time.ZoneId
import java.util.Currency

/**
 * The Items section's list (`claude/features/records.md`; `claude/main/ui.md`, *Section lists*): Filter, Export and
 * Add new above the saved records page by page, the search, sort and filter controls while Filter is on, and explicit
 * loading, empty, error and content states (`claude/main/architecture.md`, *Coding conventions*).
 */
@Composable
internal fun RecordListScreen(
    title: String,
    navigation: SectionNavigation,
    records: LazyPagingItems<Record>,
    listFields: List<FieldDefinition>,
    options: ListOptions,
    controls: ListControls,
    actions: ListActions,
    onClearSearchAndFilters: () -> Unit,
    phones: PhoneNumbers,
    currency: Currency?,
    onAddNew: () -> Unit,
    onExport: () -> Unit,
    onOpen: (String) -> Unit,
    selection: SelectionState,
    selectionActions: SelectionActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) {
    val locale = formattingLocale()
    val resources = LocalResources.current
    val text = remember(resources, phones, locale, currency) {
        FieldValueText(resources, phones, FormEnvironment(locale, currency), ZoneId.systemDefault())
    }
    // A narrowed list always shows its controls, so the user sees why records are missing.
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    val showControls = filterOpen || controls.isNarrowed
    BackHandler(enabled = selection.active) { selectionActions.clear() }
    SectionScaffold(title = title, navigation = navigation, modifier = modifier, snackbar = snackbar) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (selection.active) {
                SelectionBar(selection, selectionActions, onExport)
            } else {
                SectionActionRow(
                    filterSelected = showControls,
                    onFilter = { filterOpen = !showControls },
                    onAddNew = onAddNew,
                    onExport = onExport,
                    canExport = records.itemCount > 0
                )
            }
            if (showControls) RecordListControls(options, controls, actions)
            ListContent(records, controls.isNarrowed, onClearSearchAndFilters) {
                RecordList(records, listFields, text, selection.ids, selection.active) { id, longPress ->
                    if (selection.active || longPress) selectionActions.toggle(id) else onOpen(id)
                }
            }
        }
    }
    if (selection.confirming) DeleteSelectedDialog(selection, selectionActions)
}

/** The loading, error, no-match and empty states, otherwise the [list]. */
@Composable
private fun ListContent(
    records: LazyPagingItems<Record>,
    narrowed: Boolean,
    onClearSearchAndFilters: () -> Unit,
    list: @Composable () -> Unit
) {
    val refresh = records.loadState.refresh
    val empty = records.itemCount == 0
    when {
        refresh is LoadState.Loading && empty -> LoadingState()
        refresh is LoadState.Error && empty -> LoadFailed(onRetry = records::retry)
        refresh is LoadState.NotLoading && empty && narrowed -> NoMatch(onClearSearchAndFilters)
        refresh is LoadState.NotLoading && empty -> EmptyRecords()
        else -> list()
    }
}

/** [onTap] gets the item's ID and whether it was a long press. */
@Composable
private fun RecordList(
    records: LazyPagingItems<Record>,
    listFields: List<FieldDefinition>,
    text: FieldValueText,
    selected: Set<String>,
    selecting: Boolean,
    onTap: (String, Boolean) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(count = records.itemCount, key = records.itemKey { it.id.value }) { index ->
            records[index]?.let { record ->
                val id = record.id.value
                RecordListItem(
                    record,
                    listFields,
                    text,
                    onClick = { onTap(id, false) },
                    onLongClick = { onTap(id, true) },
                    selected = if (selecting) id in selected else null
                )
                HorizontalDivider()
            }
        }
        when (records.loadState.append) {
            is LoadState.Loading -> item { NextPageLoading(modifier = Modifier.fillMaxWidth()) }
            is LoadState.Error -> item { LoadFailed(onRetry = records::retry, modifier = Modifier.fillMaxWidth()) }
            is LoadState.NotLoading -> Unit
        }
    }
}

/**
 * The headline is the first list field; the others follow as "label: value" lines. In selection mode [selected] is
 * set and a check box shows it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecordListItem(
    record: Record,
    listFields: List<FieldDefinition>,
    text: FieldValueText,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    selected: Boolean? = null
) {
    val values = record.values
    val shown = listFields.map { field -> field to values[field.id]?.let { text.format(field, it, values) } }
    val headline = shown.firstOrNull()?.second ?: text.notSet()
    val details = shown.drop(1).map { (field, value) ->
        stringResource(R.string.records_list_field, stringResource(field.label.resId), value ?: text.notSet())
    }
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        leadingContent = selected?.let { checked -> { Checkbox(checked = checked, onCheckedChange = null) } },
        headlineContent = { Text(headline, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = details.takeIf { it.isNotEmpty() }?.let { lines ->
            { Text(lines.joinToString("\n")) }
        }
    )
}

@Composable
private fun EmptyRecords() {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.records_empty_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.records_empty_body_add),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The search or the filters leave no record; one action removes them. */
@Composable
private fun NoMatch(onClear: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.records_no_match), textAlign = TextAlign.Center)
            TextButton(onClick = onClear) { Text(stringResource(R.string.records_clear_search_and_filters)) }
        }
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit, modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier = modifier.padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.records_load_failed), textAlign = TextAlign.Center)
            Button(onClick = onRetry) { Text(stringResource(R.string.common_action_retry)) }
        }
    }
}

/** While items are selected: their number, then Cancel, Select all, Export and Delete. */
@Composable
private fun SelectionBar(selection: SelectionState, actions: SelectionActions, onExport: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        FlowRow(modifier = Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.records_selected_count, selection.ids.size),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = actions.clear, enabled = !selection.working) {
                Text(stringResource(R.string.common_action_cancel))
            }
            TextButton(onClick = actions.selectAll, enabled = !selection.working) {
                Text(stringResource(R.string.records_select_all))
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            ExportButton(onClick = onExport, enabled = !selection.working)
            FilledTonalButton(
                onClick = actions.requestDelete,
                enabled = !selection.working,
                colors = ButtonDefaults.filledTonalButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                IllustratedIcon(Illustration.DELETE, contentDescription = null, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.common_action_delete))
            }
        }
    }
}

@Composable
private fun DeleteSelectedDialog(selection: SelectionState, actions: SelectionActions) {
    AlertDialog(
        onDismissRequest = { if (!selection.working) actions.cancelDelete() },
        title = { Text(stringResource(R.string.records_delete_many_title)) },
        text = { Text(stringResource(R.string.records_delete_many_body)) },
        confirmButton = {
            BusyButton(
                text = stringResource(R.string.common_action_delete),
                busy = selection.working,
                onClick = actions.confirmDelete
            )
        },
        dismissButton = {
            TextButton(onClick = actions.cancelDelete, enabled = !selection.working) {
                Text(stringResource(R.string.common_action_cancel))
            }
        }
    )
}

/** What selection mode calls. */
internal class SelectionActions(
    val toggle: (String) -> Unit,
    val clear: () -> Unit,
    val selectAll: () -> Unit,
    val requestDelete: () -> Unit,
    val cancelDelete: () -> Unit,
    val confirmDelete: () -> Unit
)
