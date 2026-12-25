package com.businessdatamanager.core.export

import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.share.ShareCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The one export of the app, as the section lists and the export screen use it. */
interface ExportController {
    val state: StateFlow<ExportState>

    /** What the export screen opens with; `null` after the process was restarted. */
    val request: ExportRequest?

    /** Hands [request] to the export screen, unless an export is running, whose screen then shows instead. */
    fun prepare(request: ExportRequest)

    /** Ignored while a long operation runs. */
    fun start(job: ExportJob)

    /** Deletes the partial file; the state returns to [ExportState.Idle]. */
    fun cancel()
}

/** Which photos and clips belong to a job's records; `null` = none are included. */
internal fun interface AttachmentsFor {
    fun job(job: ExportJob): ExportAttachments?
}

/**
 * Runs one export at a time inside the app process, independent of any screen (`claude/features/export.md`, *Running
 * an export*): when the process ends, the export ends with it and has to be started again.
 */
class ExportRunner internal constructor(
    private val cache: ShareCache,
    private val attachments: AttachmentsFor,
    freeSpace: FreeSpace,
    diagnostics: Diagnostics,
    scope: CoroutineScope,
    operations: LongOperations = LongOperations(),
    private val files: ExportFile = ExportFile()
) : ExportController {
    private val mutableState = MutableStateFlow<ExportState>(ExportState.Idle)
    override val state: StateFlow<ExportState> = mutableState.asStateFlow()
    private val operation = FileOperation(
        LongOperation.EXPORT,
        operations,
        scope,
        freeSpace,
        mutableState,
        FileOperationEnds(ExportState.Idle, ExportState::Failed),
        FileOperationErrors(diagnostics, "export.write_failed", "export.run")
    )

    override var request: ExportRequest? = null
        private set

    override fun prepare(request: ExportRequest) {
        if (state.value is ExportState.Running) return
        this.request = request
        mutableState.value = ExportState.Idle
    }

    override fun start(job: ExportJob) {
        val progress = ExportProgress { step, records -> mutableState.update { it.with(step, records) } }
        val running = ExportState.Running(progress.preparing(), total = job.request.count)
        operation.start(job.password, running) { run(job, progress) }
    }

    override fun cancel() {
        mutableState.update { if (it is ExportState.Running) it.copy(cancelling = true) else it }
        operation.cancel()
    }

    private suspend fun run(job: ExportJob, progress: ExportProgress): ExportState {
        val linked = attachments.job(job)
        operation.missingBytes(progress.measure(job, linked))?.let { return ExportState.Failed(missingBytes = it) }
        val packed = linked != null || job.password != null
        val dataName = name(job, job.format.extension)
        val target = cache.file(if (packed) name(job, ZIP) else dataName)
        val packaging = ExportPackaging(dataName, linked?.let(progress::counting), job.password).takeIf { packed }
        val count = cache.writeComplete(target) { out ->
            files.write(
                source = progress.counting(job.request.source),
                selection = job.request.selection,
                format = job.format,
                options = job.options,
                packaging = packaging,
                out = out
            ).also { progress.finishing() }
        }
        return ExportState.Ready(
            ExportedFile(
                file = target,
                format = job.format,
                mimeType = if (packed) ZIP_MIME_TYPE else job.format.mimeType,
                recordCount = count,
                isEncrypted = job.password != null,
                options = job.options
            )
        )
    }

    private fun name(job: ExportJob, extension: String) = ExportFileName.of(
        DomainProperties.APP_SHORT_NAME,
        job.options.createdAt,
        job.options.zone,
        job.request.count,
        extension
    )

    private fun ExportState.with(step: OperationProgress<ExportPhase>, records: Int) =
        if (this is ExportState.Running) {
            copy(progress = step.notBehind(progress), records = records.coerceAtMost(total))
        } else {
            this
        }

    companion object {
        internal const val ZIP = "zip"
        const val ZIP_MIME_TYPE = "application/zip"

        /** Free space an export always leaves for the databases and the ZIP directory. */
        internal const val MARGIN = 5L * 1024 * 1024
    }
}

/** `claude/features/sharing.md`, *Mechanics*. */
val ExportFormat.mimeType: String
    get() = when (this) {
        ExportFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        ExportFormat.CSV -> "text/csv"
        ExportFormat.TXT -> "text/plain"
    }
