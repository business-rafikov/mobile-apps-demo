package com.businessdatamanager.feature.capture

import android.database.SQLException
import com.businessdatamanager.core.data.ItemDeleter
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The open delete confirmation: what goes with the item, and whether the delete is running. */
internal data class DeletionState(val photos: Int, val clips: Int, val deleting: Boolean = false)

/**
 * Delete in the update form of an existing item (`claude/features/records.md`, *Delete*): a confirmation with the
 * numbers of photos and clips that go with it, then the common deleter. A second tap while deleting is ignored.
 *
 * @param beforeDelete stops a recording or playback of the item's clips
 */
internal class ItemDeletion(
    private val scope: CoroutineScope,
    private val deleter: ItemDeleter,
    private val diagnostics: Diagnostics,
    private val beforeDelete: () -> Unit,
    private val onDone: suspend (deleted: Boolean) -> Unit
) {
    private val mutableState = MutableStateFlow<DeletionState?>(null)
    val state: StateFlow<DeletionState?> = mutableState.asStateFlow()

    fun request(recordId: String) {
        if (mutableState.value != null) return
        scope.launch {
            val impact = try {
                deleter.impact(RecordId(recordId))
            } catch (e: SQLException) {
                diagnostics.report(e, ERROR_DELETE, CONTEXT_DELETE)
                onDone(false)
                return@launch
            }
            mutableState.value = DeletionState(impact.photos, impact.clips)
        }
    }

    fun cancel() {
        if (mutableState.value?.deleting == false) mutableState.value = null
    }

    fun confirm(recordId: String) {
        val current = mutableState.value ?: return
        if (current.deleting) return
        mutableState.value = current.copy(deleting = true)
        beforeDelete()
        scope.launch {
            val deleted = try {
                deleter.delete(setOf(RecordId(recordId)))
                true
            } catch (e: SQLException) {
                diagnostics.report(e, ERROR_DELETE, CONTEXT_DELETE)
                false
            }
            mutableState.value = null
            onDone(deleted)
        }
    }

    private companion object {
        const val ERROR_DELETE = "records.delete_failed"
        const val CONTEXT_DELETE = "records.delete"
    }
}
