package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.progress.OperationProgress
import java.io.FilterInputStream
import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.onEach

/**
 * Measures an export (`claude/features/progress-feedback.md`, *Progress bar*): a record counts [RECORD_UNITS], a photo
 * or clip its bytes, and closing the file a fixed share at the end. [publish] gets a step only when the shown value
 * changes, at most every [INTERVAL_NANOS] within a phase.
 */
internal class ExportProgress(
    private val nanos: () -> Long = System::nanoTime,
    private val publish: (OperationProgress<ExportPhase>, records: Int) -> Unit
) {
    private var total = 0L
    private var done = 0L
    private var shown: OperationProgress<ExportPhase>? = null
    private var shownAt = 0L
    private var records = 0

    fun preparing() = OperationProgress(ExportPhase.PREPARING, unitsDone = 0, unitsTotal = null, canCancel = true)

    /** Counts the work of [job]. @return the free space it needs, in bytes */
    suspend fun measure(job: ExportJob, attachments: ExportAttachments?): Long {
        var bytes = 0L
        if (attachments != null) {
            job.request.source.rows(job.request.selection, job.format).collect { row ->
                currentCoroutineContext().ensureActive()
                bytes += attachments.of(row.recordId).sumOf { it.size }
            }
        }
        val work = job.request.count * RECORD_UNITS + bytes
        total = work + work / FINISHING_SHARE + 1
        return work + ExportRunner.MARGIN
    }

    fun counting(source: ExportSource): ExportSource = object : ExportSource by source {
        override fun rows(selection: RecordSelection, format: ExportFormat) = source.rows(selection, format).onEach {
            currentCoroutineContext().ensureActive()
            records++
            step(ExportPhase.RECORDS, RECORD_UNITS)
        }
    }

    fun counting(attachments: ExportAttachments) = ExportAttachments { id ->
        attachments.of(id).map { file ->
            ExportAttachment(file.folder, file.extension, file.size) { Counted(file.open()) }
        }
    }

    fun finishing() = step(ExportPhase.FINISHING, 0)

    private fun step(phase: ExportPhase, units: Long) {
        // Records added meanwhile must not fill the bar before the file is complete.
        done = (done + units).coerceAtMost(total - total / FINISHING_SHARE - 1).coerceAtLeast(0)
        val next = OperationProgress(phase, done, total, canCancel = true)
        val now = nanos()
        val last = shown
        val isDue = last == null || last.phase != phase ||
            (last.percent != next.percent && now - shownAt >= INTERVAL_NANOS)
        if (isDue) {
            shown = next
            shownAt = now
            publish(next, records)
        }
    }

    private inner class Counted(source: InputStream) : FilterInputStream(source) {
        override fun read(): Int = super.read().also { if (it >= 0) step(ExportPhase.ATTACHMENTS, 1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) step(ExportPhase.ATTACHMENTS, it.toLong()) }
    }

    companion object {
        /** About the size of a written record. */
        const val RECORD_UNITS = 2_048L

        /** Closing the file counts as one part in this many. */
        const val FINISHING_SHARE = 50
        const val INTERVAL_NANOS = 250_000_000L
    }
}
