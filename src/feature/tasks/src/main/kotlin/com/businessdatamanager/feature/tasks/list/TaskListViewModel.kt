package com.businessdatamanager.feature.tasks.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.tasks.TaskExport
import com.businessdatamanager.feature.tasks.TaskStore
import com.businessdatamanager.feature.tasks.navigation.TaskTitles
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** A task of the list with its assignee's name. */
internal data class TaskRow(val task: Task, val assignee: String?)

/** What narrows the list: the text filter, and whether done tasks are shown too. */
internal data class TaskFilter(val text: String = "", val showDone: Boolean = false)

/**
 * @property rows the tasks after the filter; `null` while they load
 * @property total how many tasks exist, so an empty list can tell "none yet" from "no match"
 */
internal data class TaskListState(val rows: List<TaskRow>? = null, val total: Int = 0)

/** The Tasks section's list (`claude/features/tasks.md`, *Task list*). */
@HiltViewModel
internal class TaskListViewModel(
    store: TaskStore,
    settings: SettingsRepository,
    private val export: TaskExport,
    private val saved: SavedStateHandle,
    background: CoroutineDispatcher
) : ViewModel() {
    @Inject
    constructor(
        store: TaskStore,
        settings: SettingsRepository,
        export: TaskExport,
        saved: SavedStateHandle
    ) : this(store, settings, export, saved, Dispatchers.Default)

    private val mutableFilter = MutableStateFlow(
        TaskFilter(saved.get<String>(KEY_FILTER).orEmpty(), saved.get<Boolean>(KEY_SHOW_DONE) ?: false)
    )
    val filter: StateFlow<TaskFilter> = mutableFilter.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())

    val state: StateFlow<TaskListState> = combine(
        store.tasks(),
        store.contacts(),
        mutableFilter,
        combine(settings.diacriticInsensitiveSearch, locale) { fold, locale -> TextSearch(locale, fold) }
    ) { tasks, contacts, filter, search ->
        val names = contacts.associate { it.id to it.name }
        val rows = tasks.filter { filter.showDone || !it.isDone }
            .map { TaskRow(it, it.assigneeId?.let(names::get)) }
            .filter { row ->
                filter.text.isBlank() || listOfNotNull(row.task.description, row.task.details, row.assignee)
                    .any { search.matches(it, filter.text) }
            }
        TaskListState(rows, tasks.size)
    }.flowOn(background).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TaskListState())

    /** Hands the tasks the list shows to the export screen. */
    fun export(titles: TaskTitles) = export.prepare(titles, state.value.rows.orEmpty().map { it.task })

    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onFilterChange(filter: TaskFilter) {
        mutableFilter.value = filter
        saved[KEY_FILTER] = filter.text
        saved[KEY_SHOW_DONE] = filter.showDone
    }

    private companion object {
        const val KEY_FILTER = "tasks.filter"
        const val KEY_SHOW_DONE = "tasks.show_done"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
