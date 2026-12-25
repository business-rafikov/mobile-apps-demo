package com.businessdatamanager.core.diagnostics

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiagnosticsLogStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var now: Instant = testNow
    private val clock = object : Clock() {
        override fun instant(): Instant = now
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
    }

    private fun entry(at: Instant, code: String = "app.start") =
        DiagnosticsEntry.create(at, EntryKind.EVENT, code, "-", testEnvironment, null)

    @Test
    fun entriesOlderThanMaxAgeAreDropped() {
        val store = DiagnosticsLogStore(folder.root, clock)
        store.append(entry(testNow.minus(Duration.ofDays(31)), "old.entry"), PLAIN)
        store.append(entry(testNow.minus(Duration.ofDays(29)), "recent.entry"), PLAIN)

        assertEquals(listOf("recent.entry"), store.entries(PLAIN).map { it.code })

        now = testNow.plus(Duration.ofDays(2))
        assertTrue(store.entries(PLAIN).isEmpty())
    }

    @Test
    fun oldestEntriesAreDroppedWhenTheSizeCapIsExceeded() {
        val lineSize = DiagnosticsEntryCodec.encode(entry(testNow, "entry.n0")).length + 1L
        val store = DiagnosticsLogStore(folder.root, clock, maxBytes = lineSize * 3)

        repeat(5) { store.append(entry(testNow, "entry.n$it"), PLAIN) }

        assertEquals(listOf("entry.n2", "entry.n3", "entry.n4"), store.entries(PLAIN).map { it.code })
        assertTrue(folder.root.resolve("diagnostics.log").length() <= lineSize * 3)
    }

    @Test
    fun damagedLinesAreIgnored() {
        folder.root.resolve("diagnostics.log").writeText("garbage\n")
        val store = DiagnosticsLogStore(folder.root, clock)

        store.append(entry(testNow), PLAIN)

        assertEquals(1, store.entries(PLAIN).size)
    }

    @Test
    fun clearRemovesAllEntries() {
        val store = DiagnosticsLogStore(folder.root, clock)
        store.append(entry(testNow), PLAIN)

        store.clear()

        assertTrue(store.entries(PLAIN).isEmpty())
    }

    private fun files() = folder.root.list().orEmpty().sorted()

    private fun codes(store: DiagnosticsLogStore, protection: LogProtection) = store.entries(protection).map { it.code }

    @Test
    fun theLogFollowsTheEncryptionInBothDirections() {
        val store = DiagnosticsLogStore(folder.root, clock)
        store.append(entry(testNow, "entry.plain"), PLAIN)
        store.append(entry(testNow, "entry.encrypted"), ENCRYPTED)
        assertEquals(listOf("diagnostics.enc"), files())
        assertFalse(folder.root.resolve("diagnostics.enc").readText().contains("entry.plain"))
        assertEquals(listOf("entry.plain", "entry.encrypted"), codes(store, ENCRYPTED))

        store.convert(PLAIN.copy(cipher = XorCipher))
        assertEquals(listOf("diagnostics.log"), files())
        assertEquals(listOf("entry.plain", "entry.encrypted"), codes(store, PLAIN))
    }

    @Test
    fun entriesWaitInTheirOwnFileUntilTheKeysWork() {
        val store = DiagnosticsLogStore(folder.root, clock)
        store.append(entry(testNow, "entry.first"), ENCRYPTED)
        store.append(entry(testNow, "entry.waiting"), NO_KEYS)
        store.append(entry(testNow, "entry.unknown"), LogProtection.UNKNOWN)
        assertEquals(listOf("diagnostics.enc", "waiting.log"), files())
        assertEquals(listOf("entry.waiting", "entry.unknown"), codes(store, NO_KEYS))

        store.convert(NO_KEYS)
        assertEquals(listOf("diagnostics.enc", "waiting.log"), files())

        store.convert(ENCRYPTED)
        assertEquals(listOf("diagnostics.enc"), files())
        assertEquals(listOf("entry.first", "entry.waiting", "entry.unknown"), codes(store, ENCRYPTED))
    }

    @Test
    fun theWaitingFileStaysSmall() {
        val store = DiagnosticsLogStore(folder.root, clock)
        val line = DiagnosticsEntryCodec.encode(entry(testNow))
        val limit = DiagnosticsLogStore.MAX_WAITING_BYTES
        folder.root.resolve("waiting.log").writeText("$line\n".repeat((limit / line.length).toInt() + 1))

        store.append(entry(testNow, "entry.last"), NO_KEYS)

        assertTrue(folder.root.resolve("waiting.log").length() <= limit)
        assertEquals("entry.last", codes(store, NO_KEYS).last())
    }

    @Test
    fun anUnreadableEncryptedLogIsReplacedAndClearDeletesEveryFile() {
        val store = DiagnosticsLogStore(folder.root, clock)
        folder.root.resolve("diagnostics.enc").writeText("of other keys")
        store.append(entry(testNow, "entry.new"), ENCRYPTED)
        assertEquals(listOf("entry.new"), codes(store, ENCRYPTED))

        store.append(entry(testNow), NO_KEYS)
        store.clear()
        assertEquals(emptyList<String>(), files())
    }

    private companion object {
        val PLAIN = LogProtection(encrypted = false, cipher = null)
        val ENCRYPTED = LogProtection(encrypted = true, cipher = XorCipher)
        val NO_KEYS = LogProtection(encrypted = true, cipher = null)
    }
}
