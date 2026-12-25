package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordReader
import java.time.Instant
import java.time.ZoneId

/** How many items and tasks are older than the retention period. */
data class ExpiredCount(val items: Int, val tasks: Int)

/**
 * @property before items, log entries and, with [deleteTasks], tasks older than this are deleted
 * @property zone for retention dates without a time
 */
data class Retention(val before: Instant, val zone: ZoneId, val deleteTasks: Boolean)

/** The cleanup of `claude/data/data-lifecycle.md`, *Retention*. Every step can be repeated after an interruption. */
class RetentionCleanup internal constructor(
    private val records: RecordReader,
    private val items: RecordDeleter,
    private val tasks: TaskService,
    private val logs: ExpiredLogs,
    private val sweep: OrphanSweep,
    private val compact: suspend () -> Unit
) {
    suspend fun count(retention: Retention) = ExpiredCount(
        items = records.countExpired(retention.before, retention.zone),
        tasks = if (retention.deleteTasks) tasks.countCreatedBefore(retention.before) else 0
    )

    /** @param retention `null` = records are kept forever: only what belongs to no record is removed */
    suspend fun run(retention: Retention?): ExpiredCount {
        val deleted = retention?.let { delete(it) } ?: ExpiredCount(0, 0)
        sweep.run(records)
        if (deleted.items + deleted.tasks >= MANY) compact()
        return deleted
    }

    private suspend fun delete(retention: Retention): ExpiredCount {
        val items = items.deleteExpired(retention.before, retention.zone).size
        val tasks = if (retention.deleteTasks) tasks.deleteCreatedBefore(retention.before).size else 0
        logs.deleteOlderThan(retention.before)
        return ExpiredCount(items, tasks)
    }

    internal companion object {
        /** Deleted records from which on giving the space back is worth rewriting the databases. */
        const val MANY = 500
    }
}

/** The export and sharing logs, which follow the retention of the records (`claude/data/system-db.md`). */
internal class ExpiredLogs(private val exports: ExportLogStore, private val shares: SharingLogStore) {
    suspend fun deleteOlderThan(cutoff: Instant) {
        exports.deleteOlderThan(cutoff)
        shares.deleteOlderThan(cutoff)
    }
}
