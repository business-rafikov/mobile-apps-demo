package com.businessdatamanager.feature.records.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.FilterDefinition
import com.businessdatamanager.core.model.domain.SortOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration

/** What the domain offers above the list; empty parts are not shown. The filter form is always offered. */
internal class ListOptions(
    val hasSearch: Boolean,
    val sortOptions: List<SortOption>,
    val filters: List<Pair<FilterDefinition, FieldDefinition>>
)

/** Callbacks of the controls above the list. */
internal class ListActions(
    val onSearchChange: (String) -> Unit,
    val onSortChange: (String) -> Unit,
    val onFilterChange: (String, FilterChoice?) -> Unit,
    val onOpenFilterForm: () -> Unit
)

/**
 * The search field, the sort menu, one chip per filter and the one that opens the filter form
 * (`claude/features/records.md`, *Search, sort and filters*).
 */
@Composable
internal fun RecordListControls(options: ListOptions, controls: ListControls, actions: ListActions) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (options.hasSearch) {
            OutlinedTextField(
                value = controls.search,
                onValueChange = actions.onSearchChange,
                label = { Text(stringResource(R.string.common_search_label)) },
                leadingIcon = { IllustratedIcon(Illustration.SEARCH, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                trailingIcon = if (controls.search.isEmpty()) {
                    null
                } else {
                    {
                        TextButton(onClick = {
                            actions.onSearchChange("")
                        }) { Text(stringResource(R.string.form_action_clear)) }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (options.sortOptions.size > 1) SortMenu(options.sortOptions, controls.sortId, actions.onSortChange)
            options.filters.forEach { (filter, field) ->
                FilterMenu(filter, field, controls.filters[filter.id]) { actions.onFilterChange(filter.id, it) }
            }
            FilterChip(
                selected = !controls.related.isEmpty,
                onClick = actions.onOpenFilterForm,
                label = { Text(stringResource(R.string.records_filter_more)) }
            )
        }
    }
}

@Composable
private fun SortMenu(options: List<SortOption>, selectedId: String?, onSelect: (String) -> Unit) {
    val selected = options.firstOrNull { it.id == selectedId } ?: options.first()
    ChipMenu(
        label = stringResource(R.string.records_sort_label, stringResource(selected.label.resId)),
        selected = false,
        entries = options.map { option -> stringResource(option.label.resId) to { onSelect(option.id) } }
    )
}

/** Any value, each value of a Yes / No or choice field, and Not set. */
@Composable
private fun FilterMenu(
    filter: FilterDefinition,
    field: FieldDefinition,
    choice: FilterChoice?,
    onSelect: (FilterChoice?) -> Unit
) {
    val values: List<Pair<String, FilterChoice>> = when (field.type) {
        FieldType.BOOLEAN -> listOf(
            stringResource(R.string.form_boolean_yes) to FilterChoice.Bool(true),
            stringResource(R.string.form_boolean_no) to FilterChoice.Bool(false)
        )

        FieldType.CHOICE -> (field.options as? ChoiceOptions.Declared)?.options.orEmpty().map {
            stringResource(it.label.resId) to FilterChoice.Option(it.key)
        }

        else -> emptyList()
    } + (stringResource(R.string.form_value_not_set) to FilterChoice.NotSet)
    val any = stringResource(R.string.records_filter_any)
    val shown = values.firstOrNull { it.second == choice }?.first ?: any
    ChipMenu(
        label = stringResource(R.string.records_filter_value, stringResource(filter.label.resId), shown),
        selected = choice != null,
        entries = listOf(any to { onSelect(null) }) + values.map { (label, value) -> label to { onSelect(value) } }
    )
}

@Composable
private fun ChipMenu(label: String, selected: Boolean, entries: List<Pair<String, () -> Unit>>) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        FilterChip(selected = selected, onClick = { open = true }, label = { Text(label) })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            entries.forEach { (text, action) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        open = false
                        action()
                    }
                )
            }
        }
    }
}
