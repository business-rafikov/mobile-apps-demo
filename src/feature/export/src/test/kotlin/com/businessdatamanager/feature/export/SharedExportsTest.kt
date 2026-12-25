package com.businessdatamanager.feature.export

import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.export.ExportRegion
import com.businessdatamanager.core.export.SharedExports
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.share.ShareTexts
import java.io.File
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SharedExportsTest {
    private val targets = mutableListOf<ShareTarget>()
    private val exports =
        SharedExports(ShareTexts(RuntimeEnvironment.getApplication(), R.string.common_action_export)) { _, target ->
            targets += target
            "id ${targets.size}"
        }

    @Test
    fun anExportIsLoggedOnceWithItsFirstTarget() = runBlocking {
        val first = exported(FILE)
        val ids = listOf(ShareTarget.EMAIL, ShareTarget.SAF).map {
            exports.shared(first, null, null).exportId?.invoke(it)
        }
        assertEquals(listOf("id 1", "id 1"), ids)
        // An equal export is still another one.
        assertEquals("id 2", exports.shared(exported(FILE), null, null).exportId?.invoke(ShareTarget.WHATSAPP))
        assertEquals(listOf(ShareTarget.EMAIL, ShareTarget.WHATSAPP), targets)
    }

    @Test
    fun theTextsAreInTheExportLanguage() {
        val french = exported(FILE).options.copy(
            texts = FakeTexts(Locale.FRENCH),
            region = ExportRegion.Localized(Locale.FRANCE),
            createdAt = Instant.parse("2026-12-24T12:00:00Z")
        )
        val message = exports.shared(exported(FILE).copy(options = french), null, "name@example.com").message
        assertTrue(message.subject, message.subject.endsWith("export de données, 24 déc. 2026"))
        assertEquals("Fichier joint : XLSX, fiches : 1260", message.body)
        assertEquals("name@example.com", message.recipient)

        val machine = exports.shared(
            exported(FILE).copy(options = french.copy(region = ExportRegion.Machine)),
            null,
            null
        )
        assertTrue(machine.message.subject.endsWith("2026-12-24"))
    }

    @Test
    fun aProtectedExportSaysNothingAboutItsContent() {
        assertNull(exports.shared(exported(FILE, isEncrypted = true), null, null).message.body)
        assertEquals("Mine", exports.shared(exported(FILE), "Mine", null).message.subject)
    }

    private companion object {
        val FILE = File("data.xlsx")
    }
}
