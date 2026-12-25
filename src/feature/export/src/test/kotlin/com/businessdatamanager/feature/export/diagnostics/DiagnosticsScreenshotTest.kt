package com.businessdatamanager.feature.export.diagnostics

import androidx.compose.runtime.Composable
import com.businessdatamanager.core.diagnostics.DiagnosticsEntry
import com.businessdatamanager.core.diagnostics.DiagnosticsEnvironment
import com.businessdatamanager.core.diagnostics.DiagnosticsReport
import com.businessdatamanager.core.diagnostics.EntryKind
import com.businessdatamanager.core.share.ShareApps
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareUiState
import java.io.File
import java.time.Instant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings → About → Send diagnostics (claude/main/robustness.md); the entries are invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class DiagnosticsScreenshotTest {
    private val capture = ScreenCapture("diagnostics_")

    @Test
    fun report() = capture("report") { Screen(READY) }

    @Test
    fun reportDark() = capture("report_dark", night = true) { Screen(READY) }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun reportRtl() = capture("report_rtl", rtl = true) { Screen(READY) }

    @Test
    fun reportFont2x() = capture("report_font_2x", fontScale = 2f) { Screen(READY) }

    @Test
    fun empty() = capture("empty") { Screen(DiagnosticsUiState.Empty) }

    @Composable
    private fun Screen(state: DiagnosticsUiState) = DiagnosticsScreen(
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = state,
        share = ShareUiState(ShareApps(hasEmail = true, messengers = emptyMap())),
        actions = ShareActions({}, {})
    )

    private companion object {
        val ENVIRONMENT = DiagnosticsEnvironment("1.2.3", 10203, "sample", 35, "Example", "Phone", "en-US", "US", false)
        val TEXT = DiagnosticsReport.of(
            listOf(
                DiagnosticsEntry.create(
                    Instant.parse("2026-01-02T03:04:05Z"),
                    EntryKind.EVENT,
                    "app.start",
                    "-",
                    ENVIRONMENT,
                    null
                ),
                DiagnosticsEntry.create(
                    Instant.parse("2026-01-02T03:05:05Z"),
                    EntryKind.ERROR,
                    "export.write_failed",
                    "export.run",
                    ENVIRONMENT,
                    IllegalStateException().apply {
                        stackTrace = arrayOf(StackTraceElement("com.example.Sample", "write", "Sample.kt", 12))
                    }
                )
            )
        )
        val READY = DiagnosticsUiState.Ready(TEXT, File("report.txt"))
    }
}
