package com.businessdatamanager.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsEntryTest {
    private val secret = "IBAN DE89 3704 0044 0532 0130 00, customer jane@example.com"

    @Test
    fun exceptionMessagesAreNeverRecorded() {
        val error = IllegalStateException(secret, IllegalArgumentException(secret))

        val entry = DiagnosticsEntry.create(
            testNow,
            EntryKind.ERROR,
            "export.failed",
            "export.xlsx.write",
            testEnvironment,
            error
        )
        val encoded = DiagnosticsEntryCodec.encode(entry)

        assertFalse(encoded.contains("IBAN"))
        assertFalse(encoded.contains("jane@example.com"))
        assertEquals(
            listOf(IllegalStateException::class.java.name, IllegalArgumentException::class.java.name),
            entry.exceptionClasses
        )
        assertTrue(entry.stackFrames.first().contains("DiagnosticsEntryTest.exceptionMessagesAreNeverRecorded"))
    }

    @Test
    fun freeTextCodesAreReplaced() {
        val entry = DiagnosticsEntry.create(testNow, EntryKind.EVENT, "saved $secret", secret, testEnvironment, null)

        assertEquals(DiagnosticsEntry.INVALID_IDENTIFIER, entry.code)
        assertEquals(DiagnosticsEntry.INVALID_IDENTIFIER, entry.contextTag)
    }

    @Test
    fun validCodesAreKept() {
        val entry = DiagnosticsEntry.create(
            testNow,
            EntryKind.EVENT,
            "storage.forecast.alert",
            "-",
            testEnvironment,
            null
        )

        assertEquals("storage.forecast.alert", entry.code)
        assertEquals(DiagnosticsEntry.NONE, entry.contextTag)
        assertTrue(entry.stackFrames.isEmpty())
    }

    @Test
    fun encodedEntryRoundTrips() {
        val entry = DiagnosticsEntry.create(
            testNow,
            EntryKind.CRASH,
            "app.crash",
            "-",
            testEnvironment,
            RuntimeException()
        )

        val decoded = DiagnosticsEntryCodec.decode(DiagnosticsEntryCodec.encode(entry))

        // The tab in the manufacturer name is replaced so the line format stays intact.
        assertEquals(entry.copy(environment = testEnvironment.copy(manufacturer = "Acme Phones")), decoded)
    }
}
