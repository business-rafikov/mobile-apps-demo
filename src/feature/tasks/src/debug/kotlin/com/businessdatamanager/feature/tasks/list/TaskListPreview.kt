package com.businessdatamanager.feature.tasks.list

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.data.TaskSeverity
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import java.time.Instant

@ScreenPreviews
@Composable
internal fun TaskListPreview() = BusinessDataManagerTheme {
    val task = Task(
        id = "1",
        description = "Order new shelves",
        details = null,
        severity = TaskSeverity.IMPORTANT,
        type = TaskType.ISSUE,
        assigneeId = null,
        createdAt = Instant.EPOCH,
        deadlineAt = null,
        cost = null,
        updatedAt = Instant.EPOCH
    )
    TaskListScreen(
        title = stringResource(R.string.home_section_tasks),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = TaskListState(listOf(TaskRow(task, "Ann Example")), 1),
        filter = TaskFilter(),
        deadlineText = { "" },
        onFilterChange = {},
        onAddNew = {},
        onExport = {},
        onOpen = {}
    )
}
