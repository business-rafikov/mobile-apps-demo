package com.businessdatamanager.feature.settings.history

import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.section.SectionNavigation
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The page of exported and shared files (claude/dev/testing.md); the entries are invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class HistoryScreenshotTest {
    private val screen = ScreenCapture("settings_")

    @Test
    fun history() = capture("history")

    @Test
    fun historyDark() = capture("history_dark", night = true)

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun historyRtl() = capture("history_rtl", rtl = true)

    @Test
    fun historyFont2x() = capture("history_font_2x", fontScale = 2f)

    @Test
    fun historyEmpty() = capture("history_empty", entries = emptyList())

    private fun capture(
        name: String,
        night: Boolean = false,
        rtl: Boolean = false,
        fontScale: Float = 1f,
        entries: List<HistoryEntry> = ENTRIES
    ) = screen(name, night, rtl, fontScale) {
        HistoryScreen(entries, SectionNavigation(onBack = {}, onHome = {}), ZoneOffset.UTC)
    }

    private companion object {
        fun entry(day: Int, kind: SharedItemKind, target: ShareTarget, format: ExportFormat? = null) = HistoryEntry(
            id = "$day",
            at = Instant.parse("2026-12-0${day}T09:30:00Z"),
            kind = kind,
            target = target,
            isEncrypted = kind == SharedItemKind.BACKUP,
            format = format,
            records = format?.let { 1234 },
            sizeBytes = 2_500_000
        )

        val ENTRIES = listOf(
            entry(5, SharedItemKind.EXPORT, ShareTarget.WHATSAPP, ExportFormat.XLSX),
            entry(4, SharedItemKind.BACKUP, ShareTarget.SAF),
            entry(3, SharedItemKind.DIAGNOSTICS, ShareTarget.EMAIL),
            entry(2, SharedItemKind.EXPORT, ShareTarget.CHOOSER)
        )
    }
}
