package com.businessdatamanager.core.export.backup

import android.database.SQLException
import com.businessdatamanager.core.data.CommonBackup
import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.ExportRunner
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.model.record.DomainBackup
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.share.ShareCache
import java.io.IOException
import java.io.InputStream
import java.security.GeneralSecurityException
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.lingala.zip4j.exception.ZipException

enum class RestorePhase { PREPARING, ATTACHMENTS, RECORDS }

enum class RestoreProblem {
    /** Not a backup of this app, or damaged. */
    NOT_A_BACKUP,

    /** Made by a newer version of the app. */
    NEWER,

    /** The stored data was not changed. */
    FAILED
}

sealed interface RestoreState {
    /** @property problem why the last file or restore did not work */
    data class Idle(val problem: RestoreProblem? = null, val missingBytes: Long? = null) : RestoreState

    /** @property isWrong the last password did not open the backup */
    data class NeedsPassword(val isWrong: Boolean) : RestoreState

    /** The backup is checked; the user chooses how it is restored. */
    data class Checked(val createdAt: Instant) : RestoreState

    /**
     * @property cancelling the user cancelled; what was unpacked is being deleted
     */
    data class Running(val progress: OperationProgress<RestorePhase>, val cancelling: Boolean = false) : RestoreState

    /** @property droppedLinks how many contacts lost their link to a phone contact */
    data class Done(val droppedLinks: Int) : RestoreState
}

/** The one restore of the app, as its screen uses it. */
interface RestoreController {
    val state: StateFlow<RestoreState>

    /** @param source opens the file the user picked */
    fun open(source: () -> InputStream?)

    /** @param password the controller clears it when the restore is closed */
    fun unlock(password: CharArray)

    fun restore(mode: RestoreMode)

    /** Possible until the existing data is changed; the state returns to [RestoreState.Idle]. */
    fun cancel()

    /** Forgets the backup and deletes its copy; ignored while it is read or restored. */
    fun close()
}

/**
 * Checks and restores one backup inside the app process (`claude/data/data-lifecycle.md`, *Restore from backup*). The
 * file is copied into the share cache first, because a ZIP needs random access; the copy stays encrypted.
 *
 * @param sweep removes links to items that neither the device nor the backup has
 */
class RestoreRunner internal constructor(
    cache: ShareCache,
    private val common: CommonBackup,
    private val domain: DomainBackup,
    private val sweep: suspend () -> Unit,
    private val freeSpace: FreeSpace,
    private val operations: LongOperations,
    private val diagnostics: Diagnostics,
    private val scope: CoroutineScope
) : RestoreController {
    private val mutableState = MutableStateFlow<RestoreState>(RestoreState.Idle())
    override val state: StateFlow<RestoreState> = mutableState.asStateFlow()
    private var running: Job? = null
    private val source = RestoreSource(cache, common, domain, freeSpace)
    private var isWriting = false

    override fun open(source: () -> InputStream?) = runStep(ERROR_CHECK) {
        val archive = this.source.open(source)
        if (archive.isEncrypted) RestoreState.NeedsPassword(isWrong = false) else this.source.check(archive)
    }

    override fun unlock(password: CharArray) {
        val archive = source.archive ?: return
        runStep(ERROR_CHECK) {
            archive.password?.fill('\u0000')
            archive.password = password
            try {
                source.check(archive)
            } catch (_: WrongPasswordException) {
                RestoreState.NeedsPassword(isWrong = true)
            }
        }
    }

    override fun restore(mode: RestoreMode) {
        val backup = source.checked ?: return
        runStep(ERROR_RESTORE) {
            val archive = backup.archive
            val needed = archive.size + ExportRunner.MARGIN
            val free = freeSpace.bytes()
            if (free < needed) return@runStep RestoreState.Idle(RestoreProblem.FAILED, needed - free)
            val context = currentCoroutineContext()
            val meter = meter(archive.size)
            var phase = RestorePhase.ATTACHMENTS
            archive.counting = { meter.counted(phase, it, canCancel = phase == RestorePhase.ATTACHMENTS) }
            val dropped = common.restore(
                reader = archive,
                contents = backup.contents,
                mode = mode,
                onWriting = {
                    startWriting(context)
                    phase = RestorePhase.RECORDS
                    meter.step(phase, canCancel = false)
                },
                restoreItems = {
                    archive.items().use { domain.restoreBackup(it, backup.manifest.domainVersion, mode) }
                }
            )
            tidyUp()
            source.forget()
            RestoreState.Done(dropped)
        }
    }

    override fun cancel() {
        synchronized(this) {
            if (isWriting) return
            running?.cancel()
        }
        mutableState.update { if (it is RestoreState.Running) it.copy(cancelling = true) else it }
    }

    override fun close() {
        if (mutableState.value is RestoreState.Running) return
        source.forget()
        mutableState.value = RestoreState.Idle()
    }

    private suspend fun meter(work: Long) = WorkMeter<RestorePhase>(work, currentCoroutineContext()) { step ->
        mutableState.update { if (it is RestoreState.Running) it.copy(progress = step.notBehind(it.progress)) else it }
    }

    /** From here on the restore can no longer be cancelled; a cancel that came first still counts. */
    private fun startWriting(context: CoroutineContext) = synchronized(this) {
        context.ensureActive()
        isWriting = true
    }

    private suspend fun tidyUp() = try {
        sweep()
    } catch (e: IOException) {
        diagnostics.report(e, ERROR_SWEEP, CONTEXT)
    } catch (e: SQLException) {
        diagnostics.report(e, ERROR_SWEEP, CONTEXT)
    }

    /** Runs one step; every failure ends in [RestoreState.Idle] with its problem and leaves the data unchanged. */
    private fun runStep(code: String, step: suspend () -> RestoreState) {
        if (!operations.start(LongOperation.RESTORE)) return
        mutableState.value =
            RestoreState.Running(OperationProgress(RestorePhase.PREPARING, 0, unitsTotal = null, canCancel = true))
        isWriting = false
        var result: RestoreState = RestoreState.Idle()
        // Known before it runs, so that a cancel at its very start reaches it.
        scope.launch(start = CoroutineStart.LAZY) {
            result = try {
                step()
            } catch (e: IOException) {
                failed(e, code)
            } catch (e: SQLException) {
                failed(e, code)
            } catch (e: GeneralSecurityException) {
                failed(e, code)
            } catch (e: IllegalArgumentException) {
                diagnostics.report(e, code, CONTEXT)
                RestoreState.Idle(RestoreProblem.NOT_A_BACKUP)
            } catch (e: IllegalStateException) {
                // Locked storage and closed databases. A cancellation is an IllegalStateException too.
                if (e is CancellationException) throw e
                failed(e, code)
            }
        }.apply {
            running = this
            invokeOnCompletion {
                if (result is RestoreState.Idle) source.forget()
                mutableState.value = result
                operations.end(LongOperation.RESTORE)
            }
            start()
        }
    }

    private fun failed(error: Exception, code: String): RestoreState {
        diagnostics.report(error, code, CONTEXT)
        // A ZIP that cannot be read to its end is damaged.
        if (error is ZipException && code == ERROR_CHECK) return RestoreState.Idle(RestoreProblem.NOT_A_BACKUP)
        val free = freeSpace.bytes()
        val missing = (ExportRunner.MARGIN - free).takeIf { it > 0 && error is IOException }
        return RestoreState.Idle(RestoreProblem.FAILED, missing)
    }

    private companion object {
        const val CONTEXT = "backup.restore"
        const val ERROR_CHECK = "backup.check_failed"
        const val ERROR_RESTORE = "backup.restore_failed"
        const val ERROR_SWEEP = "backup.sweep_failed"
    }
}
