package com.businessdatamanager.core.diagnostics

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsReportTest {
    private val environment = DiagnosticsEnvironment("1.2.0", 12, "master", 35, "Maker", "Model", "de", "", false)

    private fun entry(environment: DiagnosticsEnvironment, error: Throwable? = null) = DiagnosticsEntry.create(
        timestamp = Instant.parse("2026-12-24T10:00:00Z"),
        kind = if (error == null) EntryKind.EVENT else EntryKind.ERROR,
        code = if (error == null) "app.start" else "export.write_failed",
        contextTag = if (error == null) DiagnosticsEntry.NONE else "export.xlsx",
        environment = environment,
        error = error
    )

    @Test
    fun theReportNamesTheAppAndTheDeviceOnceUntilTheyChange() {
        val report = DiagnosticsReport.of(
            listOf(entry(environment), entry(environment), entry(environment.copy(storageEncrypted = true)))
        )
        assertEquals(
            """
            Diagnostics report
            Entries: 3

            App: master 1.2.0 (12)
            Device: Maker Model, Android API 35
            Language: de, region: -
            Storage encryption: off

            2026-12-24T10:00:00Z EVENT app.start

            2026-12-24T10:00:00Z EVENT app.start

            App: master 1.2.0 (12)
            Device: Maker Model, Android API 35
            Language: de, region: -
            Storage encryption: on

            2026-12-24T10:00:00Z EVENT app.start

            """.trimIndent(),
            report
        )
    }

    @Test
    fun anErrorHasItsClassesAndFramesButNoMessage() {
        val error = IllegalStateException("user text", NumberFormatException("more user text"))
        val lines = DiagnosticsReport.of(listOf(entry(environment, error))).lines()
        assertTrue("2026-12-24T10:00:00Z ERROR export.write_failed [export.xlsx]" in lines)
        assertTrue("  0 java.lang.IllegalStateException" in lines)
        assertTrue("  1 java.lang.NumberFormatException" in lines)
        assertTrue(lines.any { it.startsWith("    at 0 ") && "DiagnosticsReportTest" in it })
        assertFalse(lines.any { "user text" in it })
    }
}
