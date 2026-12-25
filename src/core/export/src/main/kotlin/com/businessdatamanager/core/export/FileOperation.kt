package com.businessdatamanager.core.export

import android.database.SQLException
import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.share.ShareCache
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.GeneralSecurityException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The states a [FileOperation] ends in without a file; `missingBytes` is `null` when space was not the reason. */
internal class FileOperationEnds<S>(val idle: S, val failed: (missingBytes: Long?) -> S)

/** Which error a [FileOperation] records in the diagnostics log. */
internal class FileOperationErrors(val diagnostics: Diagnostics, val code: String, val contextTag: String)

/**
 * A long operation that writes one file, such as the export or the backup: it runs one at a time in [scope], reports
 * into [state], and clears its password whichever way it ends (`claude/features/progress-feedback.md`, *Blocking
 * operations*).
 */
internal class FileOperation<S>(
    private val operation: LongOperation,
    private val operations: LongOperations,
    private val scope: CoroutineScope,
    private val freeSpace: FreeSpace,
    private val state: MutableStateFlow<S>,
    private val ends: FileOperationEnds<S>,
    private val errors: FileOperationErrors
) {
    private var job: Job? = null

    /** Runs [block], whose result is the last state; ignored while a long operation runs. */
    @Synchronized
    fun start(password: CharArray?, running: S, block: suspend () -> S) {
        if (!operations.start(operation)) {
            password?.fill('\u0000')
            return
        }
        state.value = running
        var result = ends.idle
        // Known before it runs, so that a cancel at its very start reaches it.
        scope.launch(start = CoroutineStart.LAZY) { result = guarded(block) }.apply {
            job = this
            // Also runs when the operation is cancelled before it started.
            invokeOnCompletion {
                password?.fill('\u0000')
                state.value = result
                operations.end(operation)
            }
            start()
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** How much space is missing for [needed] bytes; `null` = there is enough. */
    fun missingBytes(needed: Long): Long? = (needed - freeSpace.bytes()).takeIf { it > 0 }

    private suspend fun guarded(block: suspend () -> S): S = try {
        block()
    } catch (e: IOException) {
        failed(e)
    } catch (e: SQLException) {
        failed(e)
    } catch (e: GeneralSecurityException) {
        failed(e)
    } catch (e: IllegalStateException) {
        // Locked storage and closed databases. A cancellation is an IllegalStateException too.
        if (e is CancellationException) throw e
        failed(e)
    }

    private fun failed(error: Exception): S {
        errors.diagnostics.report(error, errors.code, errors.contextTag)
        return ends.failed(missingBytes(ExportRunner.MARGIN).takeIf { error is IOException })
    }
}

/** Writes [target] under a temporary name and renames it only when it is complete; a partial file is deleted. */
internal inline fun <T> ShareCache.writeComplete(target: File, write: (OutputStream) -> T): T {
    val partial = file("${target.name}.tmp")
    try {
        val result = FileOutputStream(partial).use { file ->
            val out = file.buffered()
            write(out).also {
                out.flush()
                file.fd.sync()
            }
        }
        if (!partial.renameTo(target)) throw IOException("rename")
        return result
    } finally {
        partial.delete()
    }
}
