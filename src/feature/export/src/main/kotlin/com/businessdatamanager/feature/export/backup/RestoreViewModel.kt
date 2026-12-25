package com.businessdatamanager.feature.export.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.openChosen
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.export.backup.RestoreController
import com.businessdatamanager.core.export.backup.RestoreState
import com.businessdatamanager.core.model.record.RestoreMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * @property isBlocked another long operation runs
 * @property password as typed; only in memory, so it is asked again after process death
 */
internal data class RestoreUiState(
    val isBlocked: Boolean = false,
    val password: String = "",
    val run: RestoreState = RestoreState.Idle()
)

/** Restores a backup (`claude/data/data-lifecycle.md`, *Backup & restore*). */
@HiltViewModel
internal class RestoreViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val restores: RestoreController,
    operations: LongOperations
) : ViewModel() {
    private val password = MutableStateFlow("")

    val state: StateFlow<RestoreUiState> = combine(operations.running, password, restores.state) {
            running,
            typed,
            run
        ->
        RestoreUiState(isBlocked = running != null && running != LongOperation.RESTORE, password = typed, run = run)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RestoreUiState(run = restores.state.value))

    fun open(uri: Uri) {
        password.value = ""
        restores.open { context.contentResolver.openChosen(uri) }
    }

    /** No app on this device can open documents. */
    fun cannotChoose() = restores.open { null }

    fun setPassword(value: String) {
        password.value = value
    }

    fun unlock() {
        restores.unlock(password.value.toCharArray())
        password.value = ""
    }

    fun restore(mode: RestoreMode) = restores.restore(mode)

    fun cancel() = restores.cancel()

    /** The screen was closed: the copy of the backup is not kept. */
    override fun onCleared() = restores.close()
}
