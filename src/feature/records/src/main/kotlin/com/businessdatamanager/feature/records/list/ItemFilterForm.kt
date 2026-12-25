package com.businessdatamanager.feature.records.list

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.RelatedFilter
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.forms.RelatedField
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.form.LabeledGroup
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold

/**
 * The filter form of the Items list (`claude/features/records.md`, *Filter form*). The choices apply with Show records;
 * Back leaves the list as it was.
 */
@Composable
internal fun ItemFilterForm(
    choices: FilterFormChoices,
    applied: RelatedFilter,
    onApply: (RelatedFilter) -> Unit,
    onClose: () -> Unit,
    onHome: () -> Unit
) {
    var filter by rememberSaveable(stateSaver = FILTER_SAVER) { mutableStateOf(applied) }
    BackHandler(onBack = onClose)
    SectionScaffold(
        title = stringResource(R.string.records_filter_more),
        navigation = SectionNavigation(onBack = onClose, onHome = onHome)
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(stringResource(R.string.records_filter_form_body))
            RelatedField(choices.contacts, filter.contacts, enabled = true) { filter = filter.copy(contacts = it) }
            RelatedField(choices.categories, filter.categories, enabled = true) {
                filter = filter.copy(categories = it)
            }
            RelatedField(choices.locations, filter.locations, enabled = true) { filter = filter.copy(locations = it) }
            TaskTypes(filter.taskTypes) { filter = filter.copy(taskTypes = it) }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = { filter = RelatedFilter() }, enabled = !filter.isEmpty) {
                    Text(stringResource(R.string.form_action_clear))
                }
                Button(onClick = { onApply(filter) }) { Text(stringResource(R.string.records_filter_apply)) }
            }
        }
    }
}

@Composable
private fun TaskTypes(selected: Set<TaskType>, onChange: (Set<TaskType>) -> Unit) {
    LabeledGroup(stringResource(R.string.records_filter_task_types), error = null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaskType.entries.forEach { type ->
                val label = when (type) {
                    TaskType.TASK -> R.string.tasks_type_task
                    TaskType.ISSUE -> R.string.tasks_type_issue
                }
                FilterChip(
                    selected = type in selected,
                    onClick = { onChange(if (type in selected) selected - type else selected + type) },
                    label = { Text(stringResource(label)) }
                )
            }
        }
    }
}

private val FILTER_SAVER = Saver<RelatedFilter, Bundle>(save = { it.toBundle() }, restore = { it.toRelatedFilter() })

/** The form of the filter that survives process death. */
internal fun RelatedFilter.toBundle() = Bundle().also {
    it.putStringArrayList(KEY_CONTACTS, ArrayList(contacts))
    it.putStringArrayList(KEY_CATEGORIES, ArrayList(categories))
    it.putStringArrayList(KEY_LOCATIONS, ArrayList(locations))
    it.putStringArrayList(KEY_TASK_TYPES, ArrayList(taskTypes.map(TaskType::key)))
}

internal fun Bundle.toRelatedFilter() = RelatedFilter(
    contacts = getStringArrayList(KEY_CONTACTS).orEmpty().toSet(),
    categories = getStringArrayList(KEY_CATEGORIES).orEmpty().toSet(),
    taskTypes = getStringArrayList(KEY_TASK_TYPES).orEmpty().map(TaskType::fromKey).toSet(),
    locations = getStringArrayList(KEY_LOCATIONS).orEmpty().toSet()
)

private const val KEY_CONTACTS = "contacts"
private const val KEY_CATEGORIES = "categories"
private const val KEY_LOCATIONS = "locations"
private const val KEY_TASK_TYPES = "task_types"
