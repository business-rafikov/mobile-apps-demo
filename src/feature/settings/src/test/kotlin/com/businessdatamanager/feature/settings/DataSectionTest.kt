package com.businessdatamanager.feature.settings

import android.os.Looper
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.ExpiredCount
import com.businessdatamanager.core.data.storage.StorageLockedException
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.CleanupInterval
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.testing.FakeDiagnostics
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.Period
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Retention and "Delete all data" (claude/data/data-lifecycle.md). */
@RunWith(RobolectricTestRunner::class)
class DataSectionTest {
    private val settings = FakeDataSettings()
    private val data = FakeExpiredData()
    private val operations = LongOperations()
    private val diagnostics = FakeDiagnostics()
    private val cleanup =
        DataCleanup(data, settings, operations, diagnostics, Clock.fixed(NOW, ZoneOffset.UTC))
    private var wipes = 0
    private var wipeError: IOException? = null
    private val vm =
        DataViewModel(settings, cleanup, { wipeError?.let { throw it } ?: wipes++ }, operations, diagnostics)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun expire() = vm.question.value as DataQuestion.Expire

    @Test
    fun shorteningCountsAsksAndThenDeletesAtOnce() {
        vm.setKeepRecords(Period.ofYears(1))
        idle()
        assertEquals(data.count, expire().count)
        assertNull("nothing is stored before the answer", settings.dataSettings.value.keepRecords)

        vm.confirmExpire()
        idle()
        assertNull(vm.question.value)
        assertEquals(Period.ofYears(1), settings.dataSettings.value.keepRecords)
        assertEquals(NOW, settings.dataSettings.value.lastCleanup)
        assertEquals(Instant.parse("2025-03-01T10:00:00Z"), data.runs.single()?.before)
        assertNull(operations.running.value)
    }

    @Test
    fun whatCannotBeStoredIsSaidAndDeletesNothing() = runBlocking {
        settings.error = IOException("failed")
        vm.setCleanupInterval(CleanupInterval.DAILY)
        idle()
        assertEquals(R.string.errors_save_failed, vm.messages.first())

        vm.setKeepRecords(Period.ofYears(1))
        idle()
        vm.confirmExpire()
        idle()
        assertTrue(expire().failed)
        assertTrue(data.runs.isEmpty())
        vm.dismiss()

        wipeError = IOException("ENOSPC")
        vm.askDeleteAll()
        vm.deleteAll()
        idle()
        assertFalse(vm.restart.value)
        assertEquals(R.string.errors_storage_full, vm.messages.first())
    }

    @Test
    fun aDismissedQuestionChangesNothing() {
        vm.setKeepRecords(Period.ofDays(30))
        idle()
        vm.dismiss()
        assertNull(vm.question.value)
        assertEquals(DataSettings(), settings.dataSettings.value)
        assertTrue(data.runs.isEmpty())
    }

    @Test
    fun keepingLongerNeedsNoQuestion() {
        settings.dataSettings.value = DataSettings(keepRecords = Period.ofDays(30))
        vm.setKeepRecords(Period.ofYears(2))
        idle()
        assertNull(vm.question.value)
        vm.setKeepRecords(null)
        idle()
        assertNull(vm.question.value)
        assertNull(settings.dataSettings.value.keepRecords)
        assertTrue(data.runs.isEmpty())
    }

    @Test
    fun tasksAreAskedAboutOnlyWhenRecordsExpire() {
        vm.setDeleteExpiredTasks(true)
        idle()
        assertNull("records are kept forever", vm.question.value)
        assertTrue(settings.dataSettings.value.deleteExpiredTasks)

        settings.dataSettings.value = DataSettings(keepRecords = Period.ofDays(30))
        vm.setDeleteExpiredTasks(true)
        idle()
        assertTrue(expire().changed.deleteExpiredTasks)
        vm.confirmExpire()
        idle()
        assertEquals(true, data.runs.single()?.deleteTasks)
        vm.setDeleteExpiredTasks(false)
        idle()
        assertNull(vm.question.value)
        assertFalse(settings.dataSettings.value.deleteExpiredTasks)
    }

    @Test
    fun aFailedCleanupCanBeTriedAgain() {
        data.error = IOException()
        vm.setKeepRecords(Period.ofDays(30))
        idle()
        vm.confirmExpire()
        idle()
        assertTrue(expire().failed)
        assertEquals(listOf("data.cleanup.failed"), diagnostics.codes)
        data.error = null
        vm.confirmExpire()
        idle()
        assertNull(vm.question.value)
        assertEquals(1, data.runs.size)
    }

    @Test
    fun aCleanupWithoutTheKeysIsTriedAgainLater() = runBlocking {
        data.error = StorageLockedException(KeyState.UNAVAILABLE)
        assertFalse(cleanup.run())
        assertNull(settings.dataSettings.value.lastCleanup)
        assertNull(operations.running.value)
    }

    @Test
    fun nothingIsDeletedWhileALongOperationRuns() {
        operations.start(LongOperation.BACKUP)
        vm.setKeepRecords(Period.ofDays(30))
        idle()
        assertEquals(DataQuestion.Blocked, vm.question.value)
        vm.dismiss()
        vm.askDeleteAll()
        assertEquals(DataQuestion.Blocked, vm.question.value)
        vm.deleteAll()
        idle()
        assertEquals(0, wipes)
        assertFalse(runBlocking { cleanup.run() })
        assertEquals(DataSettings(), settings.dataSettings.value)
    }

    @Test
    fun deletingAllAsksTwiceAndRestarts() {
        vm.askDeleteAll()
        assertEquals(DataQuestion.DeleteAll(), vm.question.value)
        vm.askAgain()
        assertEquals(DataQuestion.DeleteAll(again = true), vm.question.value)
        assertEquals(0, wipes)
        vm.deleteAll()
        idle()
        assertEquals(1, wipes)
        assertTrue(vm.restart.value)
    }

    @Test
    fun theCleanupRunsOnlyWhenTheIntervalIsOver() = runBlocking {
        fun last(ago: Duration) {
            settings.dataSettings.value =
                DataSettings(cleanupInterval = CleanupInterval.WEEKLY, lastCleanup = NOW - ago)
        }
        cleanup.runIfDue()
        assertEquals("never yet", 1, data.runs.size)
        cleanup.runIfDue()
        last(Duration.ofDays(6))
        cleanup.runIfDue()
        assertEquals(1, data.runs.size)
        last(Duration.ofDays(7))
        cleanup.runIfDue()
        assertEquals(2, data.runs.size)
        last(Duration.ofDays(-1))
        cleanup.runIfDue()
        assertEquals("the clock was wrong", 3, data.runs.size)
        assertEquals(listOf(null, null, null), data.runs)
        assertEquals(ExpiredCount(0, 0), cleanup.count(DataSettings()))
    }

    @Test
    fun aRareCallerCleansUpBeforeTheIntervalIsOver() = runBlocking {
        settings.dataSettings.value =
            DataSettings(cleanupInterval = CleanupInterval.WEEKLY, lastCleanup = NOW - Duration.ofDays(6))
        cleanup.runIfDue(ahead = Duration.ofHours(23))
        assertEquals(0, data.runs.size)
        cleanup.runIfDue(ahead = Duration.ofDays(1))
        assertEquals(1, data.runs.size)
    }

    @Test
    fun daysAreReadInEveryScript() {
        assertEquals(45, wholeNumber(" 45 "))
        assertEquals(45, wholeNumber("٤٥"))
        listOf("", "-1", "1.5", "12a", "1234567").forEach { assertNull(it, wholeNumber(it)) }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-03-01T10:00:00Z")
    }
}
