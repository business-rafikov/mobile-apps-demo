package com.businessdatamanager.feature.export.diagnostics

import android.os.Looper
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.DiagnosticsEntry
import com.businessdatamanager.core.diagnostics.DiagnosticsEnvironment
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import com.businessdatamanager.core.diagnostics.EntryKind
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.share.ShareCache
import com.businessdatamanager.feature.export.FakeSharer
import com.businessdatamanager.feature.export.ShareChoice
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** "Send diagnostics" (claude/main/robustness.md). */
@RunWith(RobolectricTestRunner::class)
class DiagnosticsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val sharer = FakeSharer()
    private val log = FakeLog()
    private val codes = mutableListOf<String>()
    private val diagnostics = object : Diagnostics {
        override fun report(error: Throwable, code: String, contextTag: String) {
            codes += code
        }

        override fun event(code: String) = Unit
    }
    private val reports =
        DiagnosticsReports(log, ShareCache(context), diagnostics, Clock.fixed(NOW, ZoneOffset.UTC))

    private fun created() = runBlocking {
        reports.create()
        reports.state.value
    }

    @Test
    fun thePreviewIsExactlyTheSentFile() {
        val ready = created() as DiagnosticsUiState.Ready
        assertEquals(ready.text, ready.file.readText())
        assertTrue(ready.file.name, ready.file.name.endsWith("_20261224-100000_diagnostics.txt"))

        val vm = DiagnosticsViewModel(reports, context, sharer)
        vm.report.awaitReady()
        vm.share(context, ShareChoice.Email)
        shadowOf(Looper.getMainLooper()).idle()
        val shared = requireNotNull(sharer.calls.single().second)
        assertEquals(SharedItemKind.DIAGNOSTICS, shared.kind)
        assertEquals("text/plain", shared.mimeType)
        assertEquals(DomainProperties.SUPPORT_EMAIL, shared.message.recipient)
        assertEquals(null, shared.message.body)
        assertEquals(ready.text, shared.file.readText())
    }

    @Test
    fun anEmptyLogHasNothingToSend() {
        log.entries = emptyList()
        assertEquals(DiagnosticsUiState.Empty, created())
    }

    @Test
    fun anUnreadableLogIsReported() {
        log.error = IOException("secret text")
        assertEquals(DiagnosticsUiState.Failed, created())
        assertEquals(listOf("diagnostics.report.failed"), codes)
    }

    /** The report is written off the main thread. */
    private fun StateFlow<DiagnosticsUiState>.awaitReady() {
        val seen = mutableListOf<DiagnosticsUiState>()
        CoroutineScope(Dispatchers.Main).launch { collect { seen += it } }
        repeat(MAX_WAITS) {
            shadowOf(Looper.getMainLooper()).idle()
            if (value is DiagnosticsUiState.Ready) return
            Thread.sleep(WAIT_MS)
        }
        error("No report: $seen")
    }

    private class FakeLog : DiagnosticsLog {
        var entries = listOf(
            DiagnosticsEntry.create(NOW, EntryKind.EVENT, "app.start", "-", ENVIRONMENT, error = null)
        )
        var error: IOException? = null

        override suspend fun entries(): List<DiagnosticsEntry> = error?.let { throw it } ?: entries

        override suspend fun clear() = Unit

        override suspend fun convert() = Unit
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-24T10:00:00Z")
        val ENVIRONMENT = DiagnosticsEnvironment("1.2.0", 12, "master", 35, "Maker", "Model", "en", "US", false)
        const val MAX_WAITS = 200
        const val WAIT_MS = 10L
    }
}
