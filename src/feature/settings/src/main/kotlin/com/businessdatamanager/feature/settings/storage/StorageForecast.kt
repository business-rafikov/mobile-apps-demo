package com.businessdatamanager.feature.settings.storage

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.storage.StorageManager
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.settings.StorageHistory
import com.businessdatamanager.core.settings.StorageHistoryRepository
import com.businessdatamanager.core.settings.StorageSample
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Measures the storage now. */
internal fun interface StorageMeter {
    /** @throws IOException when the system cannot tell */
    suspend fun measure(date: LocalDate): StorageSample
}

/** Databases and stored files; caches do not count, because the system can clear them. */
internal class DeviceStorageMeter(private val context: Context) : StorageMeter {
    override suspend fun measure(date: LocalDate): StorageSample = withContext(Dispatchers.IO) {
        val stats = context.getSystemService(StorageStatsManager::class.java)
        val folders = listOfNotNull(context.getDatabasePath(ANY_DATABASE).parentFile, context.filesDir)
        StorageSample(
            date = date,
            appBytes = folders.sumOf { folder -> folder.walk().filter(File::isFile).sumOf { it.length() } },
            totalBytes = stats.getTotalBytes(StorageManager.UUID_DEFAULT),
            freeBytes = stats.getFreeBytes(StorageManager.UUID_DEFAULT)
        )
    }

    private companion object {
        /** Only its folder is used. */
        const val ANY_DATABASE = "any"
    }
}

/** Warns before the storage of the device runs out (`claude/main/robustness.md`, *Low-storage forecast alert*). */
@Singleton
class StorageForecast internal constructor(
    private val history: StorageHistoryRepository,
    private val meter: StorageMeter,
    private val diagnostics: Diagnostics,
    private val clock: Clock
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        history: StorageHistoryRepository,
        diagnostics: Diagnostics
    ) : this(history, DeviceStorageMeter(context), diagnostics, Clock.systemDefaultZone())

    private val mutex = Mutex()

    /** Stores the sample of the day unless there is one. */
    suspend fun sample() = guarded {
        val today = LocalDate.now(clock)
        if (history.storageHistory.first().samples.none { it.date == today }) store(meter.measure(today))
    }

    internal fun today(): LocalDate = LocalDate.now(clock)

    /**
     * The first call of a day makes the forecast.
     *
     * @return the free bytes when the alert has to be shown now, otherwise `null`
     */
    internal suspend fun check(): Long? = guarded {
        val today = LocalDate.now(clock)
        if (history.storageHistory.first().lastCheck == today) return@guarded null
        val now = meter.measure(today)
        store(now)
        history.update { it.copy(lastCheck = today) }
        if (!isAlmostFull(history.storageHistory.first().samples, now)) return@guarded null
        diagnostics.event(EVENT_ALERT)
        now.freeBytes
    }

    /** The first sample of a day stays. Days in the future come from a clock that was wrong. */
    private suspend fun store(sample: StorageSample) = history.update { history: StorageHistory ->
        val past = history.samples.filter { it.date <= sample.date }
        if (past.any { it.date == sample.date }) {
            history.copy(samples = past)
        } else {
            history.copy(samples = (past + sample).takeLast(KEPT_SAMPLES))
        }
    }

    private suspend fun <T> guarded(block: suspend () -> T): T? = mutex.withLock {
        try {
            block()
        } catch (e: IOException) {
            diagnostics.report(e, ERROR_FAILED, CONTEXT)
            null
        }
    }

    internal companion object {
        const val EVENT_ALERT = "storage.forecast.alert"
        const val ERROR_FAILED = "storage.forecast.failed"
        const val CONTEXT = "storage.forecast"
        const val KEPT_SAMPLES = 30
        private const val GROWTH_DAYS = 7L
        private const val FULL_PERCENT = 95
        private const val PERCENT = 100

        /** Average growth per day over the last week; `null` = too few samples. */
        fun dailyGrowth(samples: List<StorageSample>, today: LocalDate): Long? {
            val recent = samples.filter { it.date in today.minusDays(GROWTH_DAYS)..today }
            val oldest = recent.minByOrNull { it.date } ?: return null
            val newest = recent.maxBy { it.date }
            val days = ChronoUnit.DAYS.between(oldest.date, newest.date)
            return if (days == 0L) null else ((newest.appBytes - oldest.appBytes) / days).coerceAtLeast(0)
        }

        /** Whether the device would be more than 95% full within a day. */
        fun isAlmostFull(samples: List<StorageSample>, now: StorageSample): Boolean {
            val growth = dailyGrowth(samples, now.date) ?: return false
            val projected = now.totalBytes - now.freeBytes + growth
            return projected * PERCENT > now.totalBytes * FULL_PERCENT
        }
    }
}
