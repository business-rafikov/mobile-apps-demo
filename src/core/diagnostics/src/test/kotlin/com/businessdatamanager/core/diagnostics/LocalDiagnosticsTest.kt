package com.businessdatamanager.core.diagnostics

import java.security.GeneralSecurityException
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalDiagnosticsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val originalHandler = Thread.getDefaultUncaughtExceptionHandler()

    private var protection = LogProtection(encrypted = false, cipher = null)

    @After
    fun restoreHandler() = Thread.setDefaultUncaughtExceptionHandler(originalHandler)

    @Test
    fun crashIsRecordedAndPassedToThePreviousHandler() {
        val clock = Clock.fixed(testNow, ZoneOffset.UTC)
        val store = DiagnosticsLogStore(folder.root, clock)
        var delegated: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, error -> delegated = error }
        val diagnostics = LocalDiagnostics(store, { testEnvironment }, { protection }, clock, Dispatchers.Unconfined)

        diagnostics.installCrashHandler()
        val crash = IllegalStateException("user text")
        Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), crash)

        assertSame(crash, delegated)
        assertEquals(listOf(EntryKind.CRASH), store.entries(protection).map { it.kind })
    }

    @Test
    fun reportedErrorsAndEventsAreStored() {
        val clock = Clock.fixed(testNow, ZoneOffset.UTC)
        val store = DiagnosticsLogStore(folder.root, clock)
        val diagnostics = LocalDiagnostics(store, { testEnvironment }, { protection }, clock, Dispatchers.Unconfined)

        diagnostics.event(Diagnostics.EVENT_APP_START)
        diagnostics.report(RuntimeException(), "export.failed", "export.csv.write")

        assertEquals(listOf("app.start", "export.failed"), store.entries(protection).map { it.code })
    }

    @Test
    fun aCrashUsesTheLastKnownProtectionAndEntriesNameTheEncryption() {
        val clock = Clock.fixed(testNow, ZoneOffset.UTC)
        val store = DiagnosticsLogStore(folder.root, clock)
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
        protection = LogProtection(encrypted = true, cipher = XorCipher)
        val diagnostics = LocalDiagnostics(store, { testEnvironment }, { protection }, clock, Dispatchers.Unconfined)
        diagnostics.installCrashHandler()
        fun crash() = Thread.getDefaultUncaughtExceptionHandler()
            ?.uncaughtException(Thread.currentThread(), IllegalStateException())

        crash()
        assertEquals("nothing is known yet", listOf("waiting.log"), folder.root.list()?.toList())
        diagnostics.event("entry.one")
        crash()

        assertEquals(listOf("diagnostics.enc"), folder.root.list()?.toList())
        assertEquals(listOf(false, true, true), store.entries(protection).map { it.environment.storageEncrypted })
    }

    @Test
    fun anEntryIsKeptWhenTheKeysFail() {
        val clock = Clock.fixed(testNow, ZoneOffset.UTC)
        val store = DiagnosticsLogStore(folder.root, clock)
        val broken = object : LogCipher {
            override fun encrypt(plain: ByteArray): ByteArray = throw GeneralSecurityException()
            override fun decrypt(encrypted: ByteArray): ByteArray = throw GeneralSecurityException()
        }
        protection = LogProtection(encrypted = true, cipher = broken)

        LocalDiagnostics(store, { testEnvironment }, { protection }, clock, Dispatchers.Unconfined).event("entry.one")

        assertEquals(listOf("entry.one"), store.entries(protection).map { it.code })
    }

    @Test
    fun aLogThatCannotBeWrittenNeverEndsTheApp() {
        val clock = Clock.fixed(testNow, ZoneOffset.UTC)
        // A file in the place of the folder fails every write, like a full storage.
        val store = DiagnosticsLogStore(folder.newFile("log"), clock)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        var crashes = 0
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> crashes++ }
        try {
            LocalDiagnostics(store, { testEnvironment }, { protection }, clock, Dispatchers.Unconfined)
                .event("entry.one")
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }

        assertEquals(0, crashes)
    }
}
