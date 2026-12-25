package com.businessdatamanager.feature.tasks.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.data.TaskSeverity
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.section.SectionList
import com.businessdatamanager.core.ui.section.SectionListCallbacks
import com.businessdatamanager.core.ui.section.SectionListContent
import com.businessdatamanager.core.ui.section.SectionListTexts
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.tasks.label
import java.time.Instant

/**
 * The Tasks section's list (`claude/features/tasks.md`, *Task list*). A tap opens the task's form.
 *
 * @param deadlineText formats a deadline with the formatting locale
 */
@Composable
internal fun TaskListScreen(
    title: String,
    navigation: SectionNavigation,
    state: TaskListState,
    filter: TaskFilter,
    deadlineText: (Instant) -> String,
    onFilterChange: (TaskFilter) -> Unit,
    onAddNew: () -> Unit,
    onExport: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    SectionList(
        texts = SectionListTexts(
            title,
            emptyTitle = stringResource(R.string.tasks_empty_title),
            noMatch = stringResource(R.string.tasks_no_match),
            emptyBody = stringResource(R.string.tasks_empty_body)
        ),
        navigation = navigation,
        content = SectionListContent(state.rows, state.total, key = { it.task.id }),
        filter = filter.text,
        callbacks = SectionListCallbacks({ onFilterChange(filter.copy(text = it)) }, onAddNew, onExport),
        modifier = modifier,
        extraFilter = {
            if (state.total > 0) {
                FilterChip(
                    selected = filter.showDone,
                    onClick = { onFilterChange(filter.copy(showDone = !filter.showDone)) },
                    label = { Text(stringResource(R.string.tasks_show_done)) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    ) { row -> TaskItem(row, deadlineText) { onOpen(row.task.id) } }
}

@Composable
private fun TaskItem(row: TaskRow, deadlineText: (Instant) -> String, onClick: () -> Unit) {
    val task = row.task
    val details = listOfNotNull(
        marks(task).joinToString(", ").ifEmpty { null },
        task.deadlineAt?.let { labeled(R.string.tasks_deadline_label, deadlineText(it)) },
        row.assignee?.let { labeled(R.string.tasks_assignee_label, it) }
    )
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(task.description, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = details.takeIf { it.isNotEmpty() }?.let { { Text(it.joinToString("\n")) } }
    )
}

/** Done, and what differs from a standard task. */
@Composable
private fun marks(task: Task): List<String> = listOfNotNull(
    R.string.tasks_done_label.takeIf { task.isDone },
    task.type.label.takeIf { task.type != TaskType.TASK },
    task.severity.label.takeIf { task.severity != TaskSeverity.STANDARD }
).map { stringResource(it) }

@Composable
private fun labeled(label: Int, value: String) =
    stringResource(R.string.records_list_field, stringResource(label), value)
