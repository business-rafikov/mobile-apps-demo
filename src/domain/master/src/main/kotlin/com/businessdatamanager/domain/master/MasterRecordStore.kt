package com.businessdatamanager.domain.master

import androidx.room.withTransaction
import com.businessdatamanager.core.model.record.Page
import com.businessdatamanager.core.model.record.PageKey
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.domain.master.db.MasterDatabase
import com.businessdatamanager.domain.master.db.MasterDatabaseSource
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The record store of the master domain over the `items` table of `domain.db` (`claude/domain/main.md`, *Record
 * store*, *List*). Lists are keyset-paged in their order with `id` as the tie-breaker ([MasterListQuery]); a
 * title-sorted list first gives every item a collation key of the query's locale ([TitleCollation]).
 */
@Singleton
@Suppress("TooManyFunctions") // One function per member of the RecordStore contract.
internal class MasterRecordStore internal constructor(
    private val source: MasterDatabaseSource,
    config: MasterDomainConfig,
    private val collation: TitleCollation
) : RecordStore {
    @Inject
    constructor(source: MasterDatabaseSource, config: MasterDomainConfig) : this(source, config, TitleCollation())

    private val items = MasterItems(config, collation)
    private val collationLock = Mutex()

    private val backup = MasterBackup(items)

    override val backupSchemaVersion: Int = MasterBackup.SCHEMA_VERSION

    override suspend fun count(query: RecordQuery): Int = db().items().count(MasterListQuery(query).count())

    override suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record> {
        require(limit > 0) { "limit must be positive" }
        val list = MasterListQuery(query)
        if (list.sort == MasterSort.TITLE) updateCollation(query.locale)
        val rows = db().items().page(list.page(after, limit))
        val next = rows.takeIf { it.size == limit }?.last()?.let(list::keyOf)
        return Page(rows.map(items::toRecord), next)
    }

    override suspend fun load(id: RecordId): Record? = db().items().load(id.value)?.let(items::toRecord)

    override fun observe(id: RecordId): Flow<Record?> = flow {
        emitAll(db().items().observe(id.value).map { entity -> entity?.let(items::toRecord) })
    }

    override fun changes(): Flow<Unit> = flow {
        emitAll(db().invalidationTracker.createFlow("items").map { })
    }

    override suspend fun existingIds(candidates: Set<RecordId>): Set<RecordId> {
        val dao = db().items()
        return candidates.map { it.value }.chunked(CHUNK).flatMap { dao.existing(it) }.map(::RecordId).toSet()
    }

    override suspend fun save(record: Record) {
        val entity = items.toEntity(record)
        db().items().upsert(listOf(entity))
    }

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> {
        val database = db()
        val dao = database.items()
        return database.withTransaction {
            ids.map { it.value }.chunked(CHUNK).flatMap { chunk ->
                dao.existing(chunk).also { dao.delete(it) }
            }
        }.map(::RecordId).toSet()
    }

    /** Master's retention date is the creation time (`retentionDateField` = none), so [zone] is not needed. */
    override suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId> {
        val database = db()
        val dao = database.items()
        return database.withTransaction {
            dao.idsCreatedBefore(cutoff).also { dao.deleteCreatedBefore(cutoff) }
        }.map(::RecordId).toSet()
    }

    override suspend fun countExpired(cutoff: Instant, zone: ZoneId): Int = db().items().countCreatedBefore(cutoff)

    override suspend fun deleteAll() = db().items().deleteAll()

    override suspend fun writeBackup(output: OutputStream) = backup.write(db(), output)

    override suspend fun restoreBackup(input: InputStream, schemaVersion: Int, mode: RestoreMode) {
        require(schemaVersion in 1..backupSchemaVersion) { "Unsupported backup schema version $schemaVersion" }
        backup.restore(db(), input, mode)
    }

    private suspend fun db(): MasterDatabase = source.database()

    /**
     * Switches the collation to [locale] and gives every item made for another locale a new key, page by page; items
     * saved meanwhile get keys of the new locale already. Runs once after each change of the language or region.
     */
    private suspend fun updateCollation(locale: Locale) = collationLock.withLock {
        val tag = collation.use(locale)
        val dao = db().items()
        while (true) {
            val stale = dao.staleTitles(tag, CHUNK)
            if (stale.isEmpty()) break
            db().withTransaction { stale.forEach { dao.setCollation(it.id, collation.key(it.title), tag) } }
        }
    }

    companion object {
        /** IDs per `IN (…)` query, below SQLite's limit of bound parameters. */
        const val CHUNK = 500
    }
}
