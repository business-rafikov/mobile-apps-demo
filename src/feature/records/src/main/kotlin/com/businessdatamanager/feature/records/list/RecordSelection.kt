package com.businessdatamanager.feature.records.list

import android.database.SQLException
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.data.ItemDeleter
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The selected items of the list and their deletion (`claude/features/records.md`, *Delete*).
 *
 * @property ids the selected items; empty = not in selection mode
 * @property confirming the delete confirmation is open
 * @property working Select all or the delete is running
 */
internal data class SelectionState(
    val ids: Set<String> = emptySet(),
    val confirming: Boolean = false,
    val working: Boolean = false
) {
    val active: Boolean get() = ids.isNotEmpty()
}

/**
 * Selection mode of the Items list: a long press selects an item, taps add or remove more, Select all takes every
 * item the list shows (after search and filters, all pages), Delete asks and deletes them. A selection of up to
 * [MAX_SAVED] items survives process death.
 */
internal class RecordSelection(
    private val scope: CoroutineScope,
    private val records: RecordReader,
    private val deleter: ItemDeleter,
    private val diagnostics: Diagnostics,
    private val saved: SavedStateHandle,
    private val onDeleteFailed: () -> Unit
) {
    private val mutableState = MutableStateFlow(
        SelectionState(ids = saved.get<ArrayList<String>>(KEY_SELECTED).orEmpty().toSet())
    )
    val state: StateFlow<SelectionState> = mutableState.asStateFlow()

    /** A long press: starts selection mode, or adds or removes the item while it is on. */
    fun toggle(id: String) = change { it.copy(ids = if (id in it.ids) it.ids - id else it.ids + id) }

    fun clear() = change { if (it.working) it else SelectionState() }

    /** Selects every item of [query], reading the store page by page. */
    fun selectAll(query: RecordQuery) {
        if (mutableState.value.working) return
        change { it.copy(working = true) }
        scope.launch {
            val all = try {
                buildSet<String> {
                    var after: PageKey? = null
                    do {
                        val page = records.loadPage(query, after, SELECT_ALL_PAGE)
                        page.items.forEach { record -> add(record.id.value) }
                        after = page.next
                    } while (after != null)
                }
            } catch (e: SQLException) {
                diagnostics.report(e, ERROR_SELECT_ALL, CONTEXT_SELECTION)
                null
            }
            change { state -> state.copy(ids = all ?: state.ids, working = false) }
        }
    }

    fun requestDelete() = change { if (it.active && !it.working) it.copy(confirming = true) else it }

    fun cancelDelete() = change { if (it.working) it else it.copy(confirming = false) }

    fun confirmDelete() {
        val current = mutableState.value
        if (!current.confirming || current.working) return
        change { it.copy(working = true) }
        scope.launch {
            try {
                deleter.delete(current.ids.map(::RecordId).toSet())
                change { SelectionState() }
            } catch (e: SQLException) {
                diagnostics.report(e, ERROR_DELETE, CONTEXT_SELECTION)
                change { it.copy(confirming = false, working = false) }
                onDeleteFailed()
            }
        }
    }

    private fun change(transform: (SelectionState) -> SelectionState) {
        mutableState.update(transform)
        // A very large selection (Select all) is not kept over process death; the saved state has a size limit.
        val ids = mutableState.value.ids
        saved[KEY_SELECTED] = if (ids.size <= MAX_SAVED) ArrayList(ids) else null
    }

    companion object {
        const val KEY_SELECTED = "records.selected"

        /** Select all reads the IDs in pages of this size. */
        const val SELECT_ALL_PAGE = 500

        /** At most this many selected IDs are kept in the saved state. */
        const val MAX_SAVED = 1_000

        private const val ERROR_SELECT_ALL = "records.select_all_failed"
        private const val ERROR_DELETE = "records.delete_failed"
        private const val CONTEXT_SELECTION = "records.selection"
    }
}
