package com.businessdatamanager.buildlogic.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LegalDocumentsTest {
    private fun doc(version: String?) =
        "<!--\n  Document: sample\n" + (version?.let { "  Version: $it\n" } ?: "") + "-->\n\n# Title\n\nText <!-- note --> end.\n"

    @Test
    fun stripsCommentsAndLeadingBlankLines() {
        assertEquals("# Title\n\nText  end.\n", LegalDocuments.strip(doc("1.0")))
    }

    @Test
    fun readsTheVersionOfTheHeaderOnly() {
        assertEquals(LegalDocuments.Version(2, 10), LegalDocuments.version(doc("2.10")))
        assertNull(LegalDocuments.version(doc(null)))
        assertNull(LegalDocuments.version("# Title\n\nVersion: 1.0\n"))
    }

    @Test
    fun docsVersionTakesTheHighestVersionPerDocumentInFixedOrder() {
        val version = LegalDocuments.docsVersion(
            mapOf(
                "privacy_policy" to listOf(doc("1.2"), doc("1.10")),
                "terms_of_use" to listOf(doc("1.0")),
                "domain_addendum" to listOf(doc("0.9")),
            )
        )
        assertEquals("terms=1.0;privacy=1.10;addendum=0.9", version)
        assertEquals(
            "terms=1.0;privacy=1.0",
            LegalDocuments.docsVersion(mapOf("terms_of_use" to listOf(doc("1.0")), "privacy_policy" to listOf(doc("1.0"))))
        )
    }

    @Test
    fun docsVersionFailsWithoutARequiredDocumentOrAVersion() {
        assertThrows(IllegalArgumentException::class.java) {
            LegalDocuments.docsVersion(mapOf("terms_of_use" to listOf(doc("1.0"))))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LegalDocuments.docsVersion(
                mapOf("terms_of_use" to listOf(doc(null)), "privacy_policy" to listOf(doc("1.0")))
            )
        }
    }
}
