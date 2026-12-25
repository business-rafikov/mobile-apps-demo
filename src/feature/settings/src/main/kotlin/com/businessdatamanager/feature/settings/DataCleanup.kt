package com.businessdatamanager.feature.settings

import android.database.sqlite.SQLiteException
import com.businessdatamanager.core.data.ExpiredCount
import com.businessdatamanager.core.data.Retention
import com.businessdatamanager.core.data.RetentionCleanup
import com.businessdatamanager.core.data.storage.StorageLockedException
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.settings.DataSettingsRepository
import com.businessdatamanager.core.share.ShareCache
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** What a cleanup counts and deletes; implemented with [RetentionCleanup]. */
internal interface ExpiredData {
    suspend fun count(retention: Retention): ExpiredCount

    /** @param retention `null` = no record expires */
    suspend fun delete(retention: Retention?)
}

/** Runs the cleanup with the settings of the Data section (`claude/data/data-lifecycle.md`, *Retention*). */
@Singleton
class DataCleanup internal constructor(
    private val data: ExpiredData,
    private val settings: DataSettingsRepository,
    private val operations: LongOperations,
    private val diagnostics: Diagnostics,
    private val clock: Clock
) {
    @Inject
    constructor(
        cleanup: RetentionCleanup,
        shares: ShareCache,
        settings: DataSettingsRepository,
        operations: LongOperations,
        diagnostics: Diagnostics
    ) : this(StoredExpiredData(cleanup, shares), settings, operations, diagnostics, Clock.systemDefaultZone())

    /**
     * Runs the cleanup when the last one is longer ago than the chosen interval; a missed run is caught up.
     *
     * @param ahead runs it also when it is due within this time, for a caller that may not come back earlier
     */
    suspend fun runIfDue(ahead: Duration = Duration.ZERO) {
        val current = settings.dataSettings.first()
        val now = clock.instant()
        val last = current.lastCleanup
        // A time in the future comes from a clock that was wrong.
        val isDue = last == null || last > now || last + Duration.ofDays(current.cleanupInterval.days) <= now + ahead
        if (isDue) run()
    }

    /** @return `false` when it failed or another long operation runs */
    suspend fun run(): Boolean {
        if (!operations.start(LongOperation.CLEANUP)) return false
        return try {
            data.delete(retention(settings.dataSettings.first()))
            settings.update { it.copy(lastCleanup = clock.instant()) }
            true
        } catch (e: SQLiteException) {
            failed(e)
        } catch (e: IOException) {
            failed(e)
        } catch (e: StorageLockedException) {
            // The keys cannot be used now; the next start checks them.
            failed(e)
        } finally {
            operations.end(LongOperation.CLEANUP)
        }
    }

    /** How many records a cleanup with [settings] would delete now. */
    internal suspend fun count(settings: DataSettings): ExpiredCount =
        retention(settings)?.let { data.count(it) } ?: ExpiredCount(0, 0)

    /** Records older than this are expired; `null` = none ever is. */
    internal fun cutoff(settings: DataSettings): Instant? =
        settings.keepRecords?.let { clock.instant().atZone(clock.zone).minus(it).toInstant() }

    private fun retention(settings: DataSettings): Retention? =
        cutoff(settings)?.let { Retention(it, clock.zone, settings.deleteExpiredTasks) }

    private fun failed(error: Exception): Boolean {
        diagnostics.report(error, ERROR_FAILED, CONTEXT)
        return false
    }

    private companion object {
        const val ERROR_FAILED = "data.cleanup.failed"
        const val CONTEXT = "data.cleanup"
    }
}

private class StoredExpiredData(private val cleanup: RetentionCleanup, private val shares: ShareCache) : ExpiredData {
    override suspend fun count(retention: Retention) = cleanup.count(retention)

    override suspend fun delete(retention: Retention?) {
        shares.sweep()
        cleanup.run(retention)
    }
}
