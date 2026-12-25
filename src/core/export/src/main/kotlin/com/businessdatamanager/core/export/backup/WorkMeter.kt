package com.businessdatamanager.core.export.backup

import com.businessdatamanager.core.export.ExportProgress
import com.businessdatamanager.core.model.progress.OperationProgress
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Measures a backup or restore in bytes (`claude/features/progress-feedback.md`, *Progress bar*); the end of the
 * operation keeps a fixed share. [publish] gets a step only when the shown value changes, at most every
 * [ExportProgress.INTERVAL_NANOS] within a phase.
 *
 * @param context counted streams stop with its cancellation
 */
internal class WorkMeter<P>(
    work: Long,
    private val context: CoroutineContext,
    private val nanos: () -> Long = System::nanoTime,
    private val publish: (OperationProgress<P>) -> Unit
) {
    private val total = work + work / ExportProgress.FINISHING_SHARE + 1
    private val mostDone = total - total / ExportProgress.FINISHING_SHARE - 1
    private var done = 0L
    private var shown: OperationProgress<P>? = null
    private var shownAt = 0L

    @Synchronized
    fun step(phase: P, bytes: Long = 0, canCancel: Boolean = true) {
        done = (done + bytes).coerceIn(0, mostDone.coerceAtLeast(0))
        val next = OperationProgress(phase, done, total, canCancel)
        val now = nanos()
        val last = shown
        val isDue = last == null || last.phase != phase || last.canCancel != canCancel ||
            (last.percent != next.percent && now - shownAt >= ExportProgress.INTERVAL_NANOS)
        if (isDue) {
            shown = next
            shownAt = now
            publish(next)
        }
    }

    fun counted(phase: P, source: InputStream, canCancel: Boolean = true): InputStream =
        object : FilterInputStream(source) {
            override fun read(): Int = super.read().also { if (it >= 0) count(1) }

            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, len).also { if (it > 0) count(it.toLong()) }

            private fun count(bytes: Long) {
                if (canCancel) context.ensureActive()
                step(phase, bytes, canCancel)
            }
        }

    fun counted(phase: P, target: OutputStream): OutputStream = object : FilterOutputStream(target) {
        override fun write(b: Int) {
            target.write(b)
            count(1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            target.write(b, off, len)
            count(len.toLong())
        }

        private fun count(bytes: Long) {
            context.ensureActive()
            step(phase, bytes)
        }
    }
}
