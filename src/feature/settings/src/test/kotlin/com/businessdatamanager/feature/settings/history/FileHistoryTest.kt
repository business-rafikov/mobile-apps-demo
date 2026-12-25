package com.businessdatamanager.feature.settings.history

import com.businessdatamanager.core.data.ExportLogEntry
import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.data.SharingLogEntry
import com.businessdatamanager.core.model.export.ExportFormat
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The two logs as one list (claude/features/sharing.md, *History page*). */
class FileHistoryTest {
    private fun export(id: String, hour: Int) = ExportLogEntry(id, at(hour), ExportFormat.CSV, 7, ShareTarget.SAF, true)

    private fun share(id: String, hour: Int, exportId: String?, kind: SharedItemKind = SharedItemKind.EXPORT) =
        SharingLogEntry(
            id,
            at(
                hour
            ),
            kind, ShareTarget.CHOOSER, true, "com.example.mail", "text/csv", 10, true, exportId
        )

    private fun at(hour: Int) = Instant.parse("2026-12-01T00:00:00Z").plusSeconds(hour * 3600L)

    @Test
    fun aHandOverCoversItsExportAndTheNewestComesFirst() {
        val history = fileHistory(
            exports = listOf(export("e1", 1), export("e2", 3)),
            shares = listOf(share("s1", 1, "e1"), share("s2", 5, "e1"), share("b", 4, null, SharedItemKind.BACKUP))
        )
        assertEquals(listOf("s2", "b", "e2", "s1"), history.map { it.id })
        assertEquals(ExportFormat.CSV, history.first().format)
        assertEquals(7, history.first().records)
        assertEquals(10L, history.first().sizeBytes)
        assertNull("only the export is known", history[2].sizeBytes)
    }

    @Test
    fun aHandOverStaysWhenItsExportEntryIsGone() {
        val entry = fileHistory(emptyList(), listOf(share("s", 1, exportId = null))).single()
        assertEquals(SharedItemKind.EXPORT, entry.kind)
        assertNull(entry.format)
        assertNull(entry.records)
        assertEquals("com.example.mail", entry.targetPackage)
    }
}
