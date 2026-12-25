package com.businessdatamanager.feature.tasks

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.data.TaskSeverity
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.forms.OpenedRecord
import com.businessdatamanager.core.forms.RecordDeletion
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.testing.FakeExports
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.feature.tasks.list.TaskFilter
import com.businessdatamanager.feature.tasks.list.TaskListViewModel
import com.businessdatamanager.feature.tasks.navigation.TaskTitles
import java.math.BigDecimal
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The task list's filter and the values of the task form (claude/features/tasks.md). */
@RunWith(RobolectricTestRunner::class)
class TasksTest {
    private val store = FakeTaskStore()
    private val exports = FakeExports()
    private val export = TaskExport(exports, store, FakeSettings())

    private fun list(saved: SavedStateHandle = SavedStateHandle()): TaskListViewModel {
        val vm = TaskListViewModel(store, FakeSettings(), export, saved, Dispatchers.Unconfined)
        vm.setLocale(Locale.GERMANY)
        MainScope().launch { vm.state.collect {} }
        idle()
        return vm
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun TaskListViewModel.ids() = state.value.rows?.map { it.task.id }

    @Test
    fun doneTasksAreHiddenUntilTheyAreAskedFor() {
        store.tasks.value = listOf(task("open"), task("done", done = true))
        val saved = SavedStateHandle()
        val vm = list(saved)
        assertEquals(listOf("open"), vm.ids())
        assertEquals(2, vm.state.value.total)

        vm.onFilterChange(TaskFilter(showDone = true))
        idle()
        assertEquals(listOf("open", "done"), vm.ids())
        assertEquals(TaskFilter(showDone = true), list(saved).filter.value)
    }

    @Test
    fun theFilterMatchesDescriptionDetailsAndAssignee() {
        store.contacts.value = listOf(ANN)
        store.tasks.value = listOf(
            task("a").copy(assigneeId = ANN.id),
            task("b").copy(details = "Behind the anvil"),
            task("c").copy(description = "Banane kaufen"),
            task("d")
        )
        val vm = list()
        vm.onFilterChange(TaskFilter("AN"))
        idle()
        assertEquals(listOf("a", "b", "c"), vm.ids())
        assertEquals("Ann", vm.state.value.rows?.first()?.assignee)
    }

    @Test
    fun theExportHasTheListedTasksWithNamesOfTheirRelatedRecords() = runBlocking {
        val id = "00000000-0000-0000-0000-000000000001"
        store.contacts.value = listOf(ANN)
        store.tasks.value = listOf(
            task(id).copy(assigneeId = "ann", cost = BigDecimal("12.50"), severity = TaskSeverity.CRITICAL),
            task("00000000-0000-0000-0000-000000000002", done = true)
        )
        list().export(TaskTitles(1, 2, 3, 4))
        val row = exports.rows().single()
        assertEquals(OwnerTable.TASKS, exports.request?.attachments)
        assertEquals(
            listOf("description", "type", "severity", "done", "cost", "assignee", "contacts", "items", "created"),
            row.keys.toList()
        )
        assertEquals(ExportCell.Bool(false), row["done"])
        assertEquals(ExportCell.Text("Ann"), row["assignee"])
        assertEquals(ExportCell.Text("Ann"), row["contacts"])
        assertEquals(ExportCell.Text("Drill; Saw"), row["items"])
    }

    @Test
    fun theFormKeepsEveryValueOfATask() {
        val task = task("a", done = true).copy(
            details = "Line 1\nLine 2",
            severity = TaskSeverity.CRITICAL,
            type = TaskType.ISSUE,
            deadlineAt = Instant.parse("2026-12-31T10:00:00Z"),
            cost = BigDecimal("12.50"),
            assigneeId = "ann"
        )
        val input = TaskFields.input(TaskFields.values(task), "ann")
        assertEquals(task.description, input.description)
        assertEquals(task.details, input.details)
        assertEquals(task.severity, input.severity)
        assertEquals(task.type, input.type)
        assertEquals(task.deadlineAt, input.deadlineAt)
        assertEquals(task.cost, input.cost)
        assertEquals(task.assigneeId, input.assigneeId)
        assertEquals(true, input.isDone)
    }
}

internal val ANN = Contact("ann", "Ann", null, emptyMap(), Instant.EPOCH, Instant.EPOCH)

internal fun task(id: String, done: Boolean = false) = Task(
    id = id,
    description = "Order",
    details = null,
    severity = TaskSeverity.STANDARD,
    type = TaskType.TASK,
    assigneeId = null,
    createdAt = Instant.EPOCH,
    deadlineAt = null,
    cost = null,
    updatedAt = Instant.EPOCH,
    isDone = done
)

/** Tasks and contacts in memory, for the list. */
private class FakeTaskStore : TaskStore {
    override val table = OwnerTable.TASKS
    val tasks = MutableStateFlow<List<Task>>(emptyList())
    val contacts = MutableStateFlow<List<Contact>>(emptyList())

    override fun tasks() = tasks

    override fun contacts() = contacts

    override suspend fun related(id: String) =
        RelatedToTask(setOf("ann", "deleted"), listOf("Saw", "Drill"), emptyList())

    override suspend fun load(id: String): OpenedRecord? = null

    override suspend fun save(id: String, isNew: Boolean, values: RecordValues, lists: Map<String, List<String>>) = Unit

    override suspend fun deletion(id: String) = RecordDeletion()

    override suspend fun delete(id: String) = Unit
}
