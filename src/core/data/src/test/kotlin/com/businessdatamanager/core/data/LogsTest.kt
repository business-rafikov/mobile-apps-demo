package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.export.ExportFormat
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LogsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val exports by lazy { ExportLogStore(data.system, data.clock) }
    private val sharing by lazy { SharingLogStore(data.system, data.clock) }
    private val terms by lazy { TermsAcceptanceStore(data.system, data.clock) }

    @After
    fun tearDown() = data.close()

    private fun rejects(block: suspend () -> Unit) {
        try {
            runBlocking { block() }
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    private suspend fun share(exportId: String?, kind: SharedItemKind = SharedItemKind.EXPORT, pkg: String? = null) =
        sharing.add(kind, ShareTarget.CHOOSER, true, pkg, "application/zip", 10, false, exportId)

    @Test
    fun exportAndSharingEntriesAreLinked() = runBlocking {
        val exportId = exports.add(ExportFormat.XLSX, 3, ShareTarget.EMAIL, isEncrypted = true)
        share(exportId, pkg = "com.example.mail")

        val entry = sharing.all().single()
        assertEquals(exportId, entry.exportId)
        assertEquals(ShareTarget.CHOOSER, entry.target)
        assertEquals(ExportFormat.XLSX, exports.all().single().format)
    }

    @Test
    fun deletingAnExportKeepsItsSharingEntries() = runBlocking {
        val exportId = exports.add(ExportFormat.CSV, 1, ShareTarget.SAF, isEncrypted = false)
        share(exportId)
        exports.deleteAll()

        assertNull(sharing.all().single().exportId)
    }

    @Test
    fun retentionDeletesOlderEntries() = runBlocking {
        exports.add(ExportFormat.TXT, 1, ShareTarget.TELEGRAM, isEncrypted = false)
        assertEquals(0, exports.deleteOlderThan(Instant.EPOCH))
        assertEquals(1, exports.deleteOlderThan(Instant.now().plusSeconds(1)))
    }

    @Test
    fun invalidEntriesAreRejected() {
        rejects { exports.add(ExportFormat.TXT, 0, ShareTarget.EMAIL, false) }
        rejects { exports.add(ExportFormat.TXT, 1, ShareTarget.OTHER, false) }
        rejects { share(exportId = null) }
        rejects { share(exportId = "not-a-uuid") }
        rejects { share(exportId = null, kind = SharedItemKind.BACKUP, pkg = "not a package") }
        rejects { share(exportId = null, kind = SharedItemKind.BACKUP, pkg = "a.".repeat(200) + "b") }
        rejects { terms.record("", "en") }
        rejects { terms.record("terms=1.0", "x".repeat(36)) }
    }

    @Test
    fun unknownKeysReadBackAsOther() {
        assertEquals(ShareTarget.OTHER, ShareTarget.fromKey("pigeon"))
        assertEquals(SharedItemKind.OTHER, SharedItemKind.fromKey("pigeon"))
    }

    @Test
    fun chooserPicksOfKnownMessengersUseTheirKey() {
        assertEquals(ShareTarget.VIBER, ShareTarget.forChooserPick("com.viber.voip"))
        assertEquals(ShareTarget.WHATSAPP_BUSINESS, ShareTarget.forChooserPick("com.whatsapp.w4b"))
        assertEquals(ShareTarget.TELEGRAM, ShareTarget.forChooserPick("org.thunderdog.challegram"))
        assertEquals(ShareTarget.CHOOSER, ShareTarget.forChooserPick("com.example.unknown"))
        assertEquals(ShareTarget.CHOOSER, ShareTarget.forChooserPick(null))
        // Every key is unique and stable.
        assertEquals(ShareTarget.entries.size, ShareTarget.entries.map { it.key }.toSet().size)
    }

    @Test
    fun termsAcceptanceKeepsHistory() = runBlocking {
        assertNull(terms.latest())
        terms.record("terms=1.0;privacy=1.0", "en")
        terms.record("terms=1.1;privacy=1.0", "de")

        assertEquals("terms=1.1;privacy=1.0", terms.latest()!!.docsVersion)
        assertEquals(listOf("de", "en"), terms.history().map { it.language })
        assertTrue(terms.latest()!!.isAdultConfirmed)
    }
}
