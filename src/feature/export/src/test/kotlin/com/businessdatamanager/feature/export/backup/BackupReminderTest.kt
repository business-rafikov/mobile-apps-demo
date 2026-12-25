package com.businessdatamanager.feature.export.backup

import android.database.SQLException
import android.os.Looper
import com.businessdatamanager.core.settings.BackupReminder
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.settings.DataSettingsRepository
import com.businessdatamanager.core.testing.FakeDiagnostics
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** When the main page reminds of a backup (claude/data/data-lifecycle.md, *Backup & restore*). */
@RunWith(RobolectricTestRunner::class)
class BackupReminderTest {
    private val settings = object : DataSettingsRepository {
        override val dataSettings = MutableStateFlow(DataSettings())

        override suspend fun update(transform: (DataSettings) -> DataSettings) = dataSettings.update(transform)

        override suspend fun resetAll() = error("unused")
    }
    private var lastBackup: Instant? = null

    private fun isDue(after: Duration): Boolean = viewModel(after).isDue.value

    private fun viewModel(after: Duration): BackupReminderViewModel {
        val viewModel =
            BackupReminderViewModel(settings, {
                lastBackup
            }, Clock.fixed(START + after, ZoneOffset.UTC), FakeDiagnostics())
        viewModel.check()
        idle()
        return viewModel
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun countsFromTheFirstStart() {
        assertFalse(isDue(Duration.ZERO))
        assertFalse(isDue(Duration.ofDays(29)))
        assertTrue(isDue(Duration.ofDays(30)))
    }

    @Test
    fun countsFromTheLastBackupEvenWhenItsLogEntryIsGone() {
        isDue(Duration.ZERO)
        lastBackup = START + Duration.ofDays(20)
        assertFalse(isDue(Duration.ofDays(40)))
        lastBackup = null
        assertFalse(isDue(Duration.ofDays(49)))
        assertTrue(isDue(Duration.ofDays(50)))
    }

    @Test
    fun closingItWaitsForAnotherInterval() {
        isDue(Duration.ZERO)
        val due = viewModel(Duration.ofDays(30))
        due.close()
        idle()
        assertFalse(due.isDue.value)
        assertFalse(isDue(Duration.ofDays(59)))
        assertTrue(isDue(Duration.ofDays(60)))
    }

    @Test
    fun aLogThatCannotBeReadShowsNothing() {
        isDue(Duration.ZERO)
        val viewModel = BackupReminderViewModel(
            settings,
            { throw SQLException("disk I/O error") },
            Clock.fixed(START + Duration.ofDays(40), ZoneOffset.UTC),
            FakeDiagnostics()
        )
        viewModel.check()
        idle()
        assertFalse(viewModel.isDue.value)
    }

    @Test
    fun theIntervalCanBeChangedOrTurnedOff() {
        isDue(Duration.ZERO)
        settings.dataSettings.update { it.copy(backupReminder = BackupReminder.WEEK) }
        assertTrue(isDue(Duration.ofDays(7)))
        settings.dataSettings.update { it.copy(backupReminder = BackupReminder.OFF) }
        assertFalse(isDue(Duration.ofDays(900)))
        assertEquals(START, settings.dataSettings.value.remindFrom)
    }

    private companion object {
        val START: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
