package com.businessdatamanager.recovery

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.recovery.EncryptedDataRecovery
import com.businessdatamanager.core.data.recovery.RecoveryStatus
import com.businessdatamanager.core.data.storage.MigrationPhase
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.data.storage.MigrationResult
import com.businessdatamanager.core.data.storage.StorageEncryptionMigration
import com.businessdatamanager.core.data.storage.StoredDataCheck
import com.businessdatamanager.core.data.storage.StoredDataState
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.model.progress.OperationProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the app shows at start (`claude/features/storage-encryption.md`, *Encrypted-data cleanup*). */
sealed interface StartupState {
    /** Keys are being checked; no database is open yet. */
    data object Checking : StartupState

    data object Ready : StartupState

    /** The stored data is being encrypted or decrypted; no database may be opened. */
    data class Migrating(val request: MigrationRequest) : StartupState

    /** The stored data is unchanged and usable. */
    data class MigrationFailed(val missingBytes: Long?) : StartupState

    /** The files are only partly replaced: the next start finishes it, until then nothing may open them. */
    data object MigrationUnfinished : StartupState

    /** "Delete all data" is being carried out; no database may be opened. */
    data object Wiping : StartupState

    /** Not everything could be deleted: the app stays closed until it is. */
    data object WipeFailed : StartupState

    /** The keys of the encrypted data cannot be used now, but may work later; nothing is offered for deletion. */
    data object KeysUnavailable : StartupState

    /**
     * A database is damaged; nothing was deleted.
     *
     * @property canOpen the rest of the data can still be read
     */
    data class Damaged(val canOpen: Boolean) : StartupState

    data class Recovery(val status: RecoveryStatus, val phase: RecoveryPhase = RecoveryPhase.IDLE) : StartupState
}

enum class RecoveryPhase { IDLE, CLEANING_UP, FAILED }

/**
 * Checks the keys and changes the encryption of the stored data before anything opens a database, and runs the cleanup
 * the user confirmed.
 */
@HiltViewModel
class StartupViewModel @Inject constructor(
    private val recovery: EncryptedDataRecovery,
    private val migration: StorageEncryptionMigration,
    private val migrated: MigrationSettings,
    private val wipe: DataWipe,
    private val data: StoredDataCheck,
    private val diagnostics: Diagnostics,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val mutableState = MutableStateFlow<StartupState>(StartupState.Checking)
    val state: StateFlow<StartupState> = mutableState.asStateFlow()

    val progress: StateFlow<OperationProgress<MigrationPhase>?> = migration.progress

    /** The restore page opens as soon as the app does: the user chose to restore a backup after the cleanup. */
    val openRestore: StateFlow<Boolean> = saved.getStateFlow(OPEN_RESTORE, false)

    private var migrating: Job? = null
    private var starting: Job? = null
    private var keyFailures = 0

    init {
        start()
    }

    /** Again after a failed "Delete all data", or while the keys cannot be used. */
    fun start() {
        if (starting?.isActive == true) return
        starting = viewModelScope.launch { begin() }
    }

    private suspend fun begin() = when {
        !finishWipe() -> mutableState.value = StartupState.WipeFailed
        migration.finishInterrupted() -> check()
        else -> mutableState.value = StartupState.MigrationUnfinished
    }

    /** @return `false` when "Delete all data" was confirmed but could not be completed */
    private suspend fun finishWipe(): Boolean = try {
        if (wipe.isRequested()) {
            mutableState.value = StartupState.Wiping
            wipe.run()
        }
        true
    } catch (e: IOException) {
        diagnostics.report(e, ERROR_WIPE, CONTEXT)
        false
    } catch (e: SQLiteException) {
        diagnostics.report(e, ERROR_WIPE, CONTEXT)
        false
    }

    /** Leaves the stored data as it was; possible until the copies replace it. */
    fun cancelMigration() {
        migrating?.cancel()
    }

    /** After the message about a failed migration, or to save what is left of partly damaged data. */
    fun openApp() {
        val current = mutableState.value
        val isPossible = current is StartupState.MigrationFailed || current == StartupState.Damaged(canOpen = true)
        if (isPossible) mutableState.value = StartupState.Ready
    }

    /** Called only after the confirmation on the screen about damaged data. */
    fun deleteAll() {
        if (mutableState.value !is StartupState.Damaged || starting?.isActive == true) return
        starting = viewModelScope.launch {
            if (diagnostics.attempt(ERROR_WIPE, CONTEXT) { wipe.request() } == null) {
                begin()
            } else {
                mutableState.value = StartupState.WipeFailed
            }
        }
    }

    /**
     * Called only after both confirmations on the recovery screen.
     *
     * @param thenRestore opens the restore page afterwards
     */
    fun cleanUp(thenRestore: Boolean) {
        val current = mutableState.value as? StartupState.Recovery ?: return
        if (current.phase == RecoveryPhase.CLEANING_UP) return
        saved[OPEN_RESTORE] = thenRestore
        mutableState.value = current.copy(phase = RecoveryPhase.CLEANING_UP)
        viewModelScope.launch {
            val error = diagnostics.attempt(ERROR_CLEANUP, CONTEXT) {
                recovery.cleanUp()
                check()
            }
            if (error != null) mutableState.value = current.copy(phase = RecoveryPhase.FAILED)
        }
    }

    fun onRestoreOpened() {
        saved[OPEN_RESTORE] = false
    }

    private suspend fun check() {
        mutableState.value = try {
            val status = recovery.check()
            when {
                !status.isNeeded -> {
                    val next = afterMigration()
                    if (next == StartupState.Ready) data.run().toStartup() else next
                }

                status.keyState == KeyState.UNAVAILABLE && ++keyFailures <= KEY_RETRIES -> StartupState.KeysUnavailable

                else -> StartupState.Recovery(status)
            }
        } catch (e: IOException) {
            // Never block the app on the check itself; opening an encrypted database still fails safely.
            diagnostics.report(e, ERROR_CHECK, CONTEXT)
            StartupState.Ready
        }
    }

    private suspend fun afterMigration(): StartupState {
        val request = migration.requested()
        val result = if (request == null) MigrationResult.Done else migrate(request)
        migration.completed()?.let {
            migrated.apply(it)
            migration.acknowledge()
        }
        return when (result) {
            MigrationResult.Done -> StartupState.Ready
            MigrationResult.Unfinished -> StartupState.MigrationUnfinished
            is MigrationResult.Failed -> StartupState.MigrationFailed(result.missingBytes)
        }
    }

    private suspend fun migrate(request: MigrationRequest): MigrationResult {
        mutableState.value = StartupState.Migrating(request)
        val run = viewModelScope.async { migration.run() }
        migrating = run
        run.join()
        return if (run.isCancelled) MigrationResult.Done else run.await()
    }

    private companion object {
        const val ERROR_WIPE = "data.wipe.failed"
        const val ERROR_CHECK = "crypto.recovery.check_failed"
        const val ERROR_CLEANUP = "crypto.recovery.cleanup_failed"
        const val CONTEXT = "app.startup"

        /** So often the user can only try again; if the Keystore never recovers, the cleanup must be possible. */
        const val KEY_RETRIES = 3
        const val OPEN_RESTORE = "openRestore"
    }
}

private fun StoredDataState.toStartup(): StartupState = when (this) {
    StoredDataState.INTACT -> StartupState.Ready
    StoredDataState.PARTLY_DAMAGED -> StartupState.Damaged(canOpen = true)
    StoredDataState.UNREADABLE -> StartupState.Damaged(canOpen = false)
}
