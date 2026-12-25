package com.businessdatamanager.feature.tasks

import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportRow
import com.businessdatamanager.core.model.export.FieldExportMapper
import com.businessdatamanager.core.model.export.ListExportSource
import com.businessdatamanager.core.model.export.ListExportSource.Companion.column
import com.businessdatamanager.core.model.export.ListExportSource.Companion.names
import com.businessdatamanager.core.model.export.ListExportSource.Companion.text
import com.businessdatamanager.core.model.export.ListExportSource.Companion.time
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.feature.tasks.navigation.TaskTitles
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** Hands the listed tasks to the export screen (`claude/features/export.md`, *Columns of the common sections*). */
internal class TaskExport @Inject constructor(
    private val controller: ExportController,
    private val store: TaskStore,
    private val settings: SettingsRepository
) {
    fun prepare(titles: TaskTitles, tasks: List<Task>) = controller.prepare(
        ExportRequest(
            title = titles.tasks,
            source = source(titles, tasks),
            selection = RecordSelection.All,
            count = tasks.size,
            attachments = OwnerTable.TASKS,
            hasAudio = true
        )
    )

    private fun source(titles: TaskTitles, tasks: List<Task>): ListExportSource {
        val fields = TaskFields.exported
        return ListExportSource(
            columns = fields.flatMap(FieldExportMapper::columns) + listOf(
                column("assignee", R.string.tasks_assignee_label),
                column("contacts", titles.contacts),
                column("items", titles.items),
                column("locations", titles.locations),
                column("created", R.string.export_file_created, CellType.DateTime)
            ),
            rows = flow {
                val currency = settings.currency.first()
                val contacts = store.contacts().first().associate { it.id to it.name }
                tasks.forEach { task ->
                    val values = TaskFields.values(task)
                    val related = store.related(task.id)
                    val cells = fields.flatMap { FieldExportMapper.cells(it, values, currency) } + listOf(
                        text(task.assigneeId?.let(contacts::get)),
                        names(related.contactIds.mapNotNull(contacts::get)),
                        names(related.items),
                        names(related.locations),
                        time(task.createdAt)
                    )
                    emit(ExportRow(RecordId(task.id), cells))
                }
            }
        )
    }
}
