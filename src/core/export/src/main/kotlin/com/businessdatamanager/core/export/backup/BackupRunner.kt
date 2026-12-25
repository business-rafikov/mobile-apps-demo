package com.businessdatamanager.core.export.backup

import com.businessdatamanager.core.data.BackupAttachment
import com.businessdatamanager.core.data.CommonBackup
import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.ExportFileName
import com.businessdatamanager.core.export.ExportRunner
import com.businessdatamanager.core.export.FileOperation
import com.businessdatamanager.core.export.FileOperationEnds
import com.businessdatamanager.core.export.FileOperationErrors
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.export.writeComplete
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.model.record.DomainBackup
import com.businessdatamanager.core.share.ShareCache
import java.io.File
import java.io.FileNotFoundException
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BackupPhase { PREPARING, ATTACHMENTS, RECORDS, FINISHING }

/** A finished backup in the share cache. */
data class BackupFile(val file: File, val isEncrypted: Boolean) {
    val size: Long = file.length()
}

sealed interface BackupState {
    data object Idle : BackupState

    /** @property cancelling the user cancelled; the partial file is being deleted */
    data class Running(val progress: OperationProgress<BackupPhase>, val cancelling: Boolean = false) : BackupState

    data class Ready(val backup: BackupFile) : BackupState

    /** @property missingBytes how much space must be freed; `null` = the backup failed for another reason */
    data class Failed(val missingBytes: Long? = null) : BackupState
}

/** The one backup of the app, as its screen uses it. */
interface BackupController {
    val state: StateFlow<BackupState>

    /** @param password encrypts the file; the controller clears it when the backup ends */
    fun start(password: CharArray?)

    /** Deletes the partial file; the state returns to [BackupState.Idle]. */
    fun cancel()

    /** Forgets a finished backup, so that a new one can be created; ignored while one runs. */
    fun reset()
}

/**
 * Creates one backup at a time inside the app process (`claude/data/data-lifecycle.md`, *Backup & restore*): when the
 * process ends, the backup ends with it and has to be started again.
 */
class BackupRunner internal constructor(
    private val cache: ShareCache,
    private val common: CommonBackup,
    private val domain: DomainBackup,
    freeSpace: FreeSpace,
    operations: LongOperations,
    diagnostics: Diagnostics,
    scope: CoroutineScope,
    private val clock: Clock = Clock.systemDefaultZone()
) : BackupController {
    private val mutableState = MutableStateFlow<BackupState>(BackupState.Idle)
    override val state: StateFlow<BackupState> = mutableState.asStateFlow()
    private val operation = FileOperation(
        LongOperation.BACKUP,
        operations,
        scope,
        freeSpace,
        mutableState,
        FileOperationEnds(BackupState.Idle, BackupState::Failed),
        FileOperationErrors(diagnostics, "backup.write_failed", "backup.run")
    )

    override fun start(password: CharArray?) {
        val preparing = OperationProgress(BackupPhase.PREPARING, 0, unitsTotal = null, canCancel = true)
        operation.start(password, BackupState.Running(preparing)) { run(password) }
    }

    override fun cancel() {
        mutableState.update { if (it is BackupState.Running) it.copy(cancelling = true) else it }
        operation.cancel()
    }

    override fun reset() = mutableState.update { if (it is BackupState.Running) it else BackupState.Idle }

    private suspend fun run(password: CharArray?): BackupState {
        val attachments = common.attachments()
        // The dump is text: at most about twice the size of the database pages it comes from.
        val work = attachments.sumOf { it.size } + common.databaseBytes() * 2
        operation.missingBytes(work + ExportRunner.MARGIN)?.let { return BackupState.Failed(missingBytes = it) }
        val meter = WorkMeter<BackupPhase>(work, currentCoroutineContext()) { step ->
            mutableState.update {
                if (it is BackupState.Running) it.copy(progress = step.notBehind(it.progress)) else it
            }
        }
        val target = cache.file(ExportFileName.backup(DomainProperties.APP_SHORT_NAME, clock.instant(), clock.zone))
        cache.writeComplete(target) { out ->
            BackupArchiveWriter(out, password).use { write(it, attachments, meter) }
        }
        return BackupState.Ready(BackupFile(target, isEncrypted = password != null))
    }

    /** Photos and clips first, so that the dump lists exactly those the file contains. */
    private suspend fun write(
        archive: BackupArchiveWriter,
        attachments: List<BackupAttachment>,
        meter: WorkMeter<BackupPhase>
    ) {
        val manifest = BackupManifest(
            DomainProperties.DOMAIN_ID,
            common.schemaVersion,
            domain.backupSchemaVersion,
            clock.instant()
        )
        archive.entry(BackupEntries.MANIFEST) { manifest.write(it) }
        val entries = HashSet<String>()
        attachments.forEach { attachment ->
            val source = try {
                attachment.open()
            } catch (_: FileNotFoundException) {
                // Deleted since the start of the backup.
                return@forEach
            }
            source.use { input ->
                archive.entry(attachment.entry) { meter.counted(BackupPhase.ATTACHMENTS, input).copyTo(it) }
            }
            entries += attachment.entry
        }
        archive.entry(BackupEntries.ITEMS) { domain.writeBackup(meter.counted(BackupPhase.RECORDS, it)) }
        archive.entry(BackupEntries.COMMON) { common.write(meter.counted(BackupPhase.RECORDS, it), entries) }
        meter.step(BackupPhase.FINISHING)
    }
}
