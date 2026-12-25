package com.businessdatamanager.feature.settings.storage

import android.os.Looper
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.settings.StorageHistory
import com.businessdatamanager.core.settings.StorageHistoryRepository
import com.businessdatamanager.core.settings.StorageSample
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** When the app warns of a full device (claude/main/robustness.md, *Low-storage forecast alert*). */
@RunWith(RobolectricTestRunner::class)
class StorageForecastTest {
    private var today: LocalDate = DAY
    private var app = 0L
    private var free = 50L
    private var fails = false
    private val events = mutableListOf<String>()

    private val history = object : StorageHistoryRepository {
        override val storageHistory = MutableStateFlow(StorageHistory())

        override suspend fun update(transform: (StorageHistory) -> StorageHistory) = storageHistory.update(transform)
    }
    private val diagnostics = object : Diagnostics {
        override fun report(error: Throwable, code: String, contextTag: String) {
            events += code
        }

        override fun event(code: String) {
            events += code
        }
    }
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = today.atTime(12, 0).toInstant(ZoneOffset.UTC)
    }
    private val forecast = StorageForecast(history, { date ->
        if (fails) throw IOException()
        StorageSample(date, app, TOTAL, free)
    }, diagnostics, clock)

    private fun sample(daysAgo: Long, app: Long) = StorageSample(DAY.minusDays(daysAgo), app, TOTAL, 0)

    private fun growth(vararg samples: StorageSample) = StorageForecast.dailyGrowth(samples.toList(), DAY)

    @Test
    fun growthIsTheAverageOfTheLastWeek() {
        assertNull(growth())
        assertNull(growth(sample(0, 5)))
        assertNull("the same day", growth(sample(0, 5), sample(0, 9)))
        assertNull("the older one is too old", growth(sample(8, 0), sample(0, 9)))
        assertEquals(10L, growth(sample(8, 500), sample(7, 0), sample(3, 60), sample(0, 70)))
        assertEquals("deleted data", 0L, growth(sample(2, 70), sample(0, 10)))
    }

    @Test
    fun theAlertStartsAboveNinetyFivePercent() {
        fun isAlmostFull(free: Long, growth: Long) = StorageForecast.isAlmostFull(
            listOf(sample(1, 0), sample(0, growth)),
            StorageSample(DAY, growth, TOTAL, free)
        )
        assertFalse("exactly 95%", isAlmostFull(free = 60, growth = 10))
        assertFalse("just below", isAlmostFull(free = 61, growth = 10))
        assertTrue("just above", isAlmostFull(free = 59, growth = 10))
        assertTrue("already full", isAlmostFull(free = 49, growth = 0))
        assertFalse("no forecast", StorageForecast.isAlmostFull(listOf(sample(0, 0)), sample(0, 0)))
    }

    @Test
    fun oneSampleADayIsKeptForThirtyDays() = runBlocking {
        repeat(35) {
            today = DAY.plusDays(it.toLong())
            app = it.toLong()
            forecast.sample()
            app = 1000
            forecast.sample()
        }
        val samples = history.storageHistory.value.samples
        assertEquals((5L until 35L).toList(), samples.map { it.appBytes })

        today = DAY.plusDays(10)
        forecast.check()
        assertEquals("days of a wrong clock are dropped", today, history.storageHistory.value.samples.last().date)
    }

    private fun viewModelAt(viewModel: StorageAlertViewModel, day: LocalDate): Long? {
        today = day
        viewModel.check()
        shadowOf(Looper.getMainLooper()).idle()
        return viewModel.freeBytes.value
    }

    @Test
    fun theAlertIsShownOncePerDay() {
        val viewModel = StorageAlertViewModel(forecast)
        assertNull("no forecast on the first day", viewModelAt(viewModel, DAY))
        free = 20
        assertNull("one check a day", viewModelAt(viewModel, DAY))
        assertEquals(20L, viewModelAt(viewModel, DAY.plusDays(1)))
        assertEquals("still open", 20L, viewModelAt(viewModel, DAY.plusDays(1)))
        viewModel.close()
        assertNull("closed for the day", viewModelAt(viewModel, DAY.plusDays(1)))
        assertNull("also after a restart", viewModelAt(StorageAlertViewModel(forecast), DAY.plusDays(1)))
        assertEquals(20L, viewModelAt(viewModel, DAY.plusDays(2)))
        free = 500
        assertNull("the condition is gone", viewModelAt(viewModel, DAY.plusDays(3)))
        assertEquals(listOf("storage.forecast.alert", "storage.forecast.alert"), events)
    }

    @Test
    fun aFailedMeasurementIsOnlyRecorded() = runBlocking {
        fails = true
        forecast.sample()
        assertNull(forecast.check())
        assertEquals(listOf("storage.forecast.failed", "storage.forecast.failed"), events)
    }

    private companion object {
        const val TOTAL = 1000L
        val DAY: LocalDate = LocalDate.of(2026, 3, 10)
    }
}
