package com.businessdatamanager.core.export

import android.app.Application
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.model.export.CellType
import com.businessdatamanager.core.model.export.ExportCell
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportSource
import com.businessdatamanager.core.model.export.RecordSelection
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.share.ShareCache
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ExportRunnerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val folder: File = context.cacheDir.resolve(ShareCache.DIRECTORY)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val codes = mutableListOf<String>()
    private var free = Long.MAX_VALUE
    private val source = FakeSource(listOf(CellType.Text to List(3) { ExportCell.Text("row $it") }))
    private val clip = ExportAttachments { listOf(ExportAttachment("audio", "m4a", 4) { ByteArray(4).inputStream() }) }

    private val runner = ExportRunner(
        cache = ShareCache(context),
        attachments = { job -> clip.takeIf { job.includeAudio } },
        freeSpace = { free },
        diagnostics = object : Diagnostics {
            override fun report(error: Throwable, code: String, contextTag: String) {
                codes += code
            }

            override fun event(code: String) = Unit
        },
        scope = scope
    )

    @After
    fun tearDown() = scope.cancel()

    private fun job(source: ExportSource = this.source, audio: Boolean = false, password: CharArray? = null) =
        ExportJob(
            ExportRequest(0, source, RecordSelection.All, 3, OwnerTable.ITEMS, hasAudio = true),
            ExportFormat.CSV,
            options(),
            includeAudio = audio,
            password = password
        )

    private suspend fun finished() = withTimeout(10_000) { runner.state.first { it !is ExportState.Running } }

    private fun emitting(then: suspend () -> Unit) = object : ExportSource by source {
        override fun rows(selection: RecordSelection, format: ExportFormat) = flow {
            source.rows(selection, format).collect { emit(it) }
            then()
        }
    }

    @Test
    fun aPlainExportIsTheDataFile() = runBlocking {
        runner.start(job())
        val file = (finished() as ExportState.Ready).file

        assertEquals("text/csv", file.mimeType)
        assertEquals(3, file.recordCount)
        assertArrayEquals(export(source, ExportFormat.CSV), file.file.readBytes())
        assertEquals(listOf(file.file.name), folder.list()?.toList())
    }

    @Test
    fun attachmentsOrAPasswordMakeItAZipAndThePasswordIsCleared() = runBlocking {
        val password = "correct horse".toCharArray()
        runner.start(job(audio = true, password = password))
        val file = (finished() as ExportState.Ready).file

        assertEquals("application/zip", file.mimeType)
        assertTrue(file.isEncrypted)
        assertTrue(file.file.name.endsWith("_3records.zip"))
        assertTrue(password.all { it == '\u0000' })
    }

    @Test
    fun withoutEnoughSpaceNothingIsWritten() = runBlocking {
        free = 1_000
        runner.start(job())
        val failed = finished() as ExportState.Failed

        assertEquals(3 * ExportProgress.RECORD_UNITS + ExportRunner.MARGIN - free, failed.missingBytes)
        assertTrue(folder.list().isNullOrEmpty())
    }

    @Test
    fun aFailureLeavesNoPartialFile() = runBlocking {
        runner.start(job(emitting { throw IOException("secret") }))

        assertNull((finished() as ExportState.Failed).missingBytes)
        assertEquals(listOf("export.write_failed"), codes)
        assertTrue(folder.list().isNullOrEmpty())
    }

    @Test
    fun cancellingDeletesThePartialFileAndASecondStartIsIgnored() = runBlocking {
        runner.start(job(emitting { awaitCancellation() }))
        withTimeout(10_000) {
            runner.state.first { it is ExportState.Running && it.progress.phase == ExportPhase.RECORDS }
        }
        runner.start(job())
        assertTrue(runner.state.value is ExportState.Running)

        runner.cancel()
        assertEquals(ExportState.Idle, finished())
        assertTrue(folder.list().isNullOrEmpty())
    }

    @Test
    fun theProgressGrowsByWorkAndNeverShowsAFullBar() = runBlocking {
        val steps = mutableListOf<OperationProgress<ExportPhase>>()
        var time = 0L
        val clock = { ExportProgress.INTERVAL_NANOS.also { time += it }.let { time } }
        val progress = ExportProgress(clock) { step, _ -> steps += step }
        assertEquals(12L + 3 * ExportProgress.RECORD_UNITS + ExportRunner.MARGIN, progress.measure(job(), clip))
        progress.counting(source).rows(RecordSelection.All, ExportFormat.CSV).collect { }
        progress.counting(clip).of(source.ids.first()).forEach { file -> file.open().use { it.readBytes() } }
        progress.finishing()

        assertEquals(steps.map { it.unitsDone }.sorted(), steps.map { it.unitsDone })
        assertEquals(ExportPhase.FINISHING, steps.last().phase)
        assertTrue(steps.all { (it.percent ?: 0) < 100 })
    }
}
