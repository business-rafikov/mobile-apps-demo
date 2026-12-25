package com.businessdatamanager.core.model.record

import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

/**
 * The record-store contract every domain implements on top of the `items` table of its domain database
 * (`claude/domain/domain-db.md`, claude/main/branches.md, *Databases across branches*, claude/main/architecture.md,
 * *Domain contracts*, claude/data/common-db.md). Records are the domain's items. Common features
 * (lists, capture, retention, delete-all, backup, orphan sweep) use only this contract and never read domain tables.
 */
interface RecordStore :
    RecordReader,
    RecordWriter,
    DomainBackup

/** Reading records. Lists use keyset paging; `:feature:records` wraps [loadPage] in a Paging 3 `PagingSource`. */
interface RecordReader {
    suspend fun count(query: RecordQuery): Int

    /** Records after [after] (`null` = from the start), at most [limit]. */
    suspend fun loadPage(query: RecordQuery, after: PageKey?, limit: Int): Page<Record>

    suspend fun load(id: RecordId): Record?

    /** Emits the record and every change to it; `null` after it was deleted. */
    fun observe(id: RecordId): Flow<Record?>

    /**
     * Emits at once and after every change to the records (save, delete, retention, restore), so lists that show
     * pages of them reload.
     */
    fun changes(): Flow<Unit>

    /** Which of [candidates] still exist. Used by the orphan sweep of the photo and audio services. */
    suspend fun existingIds(candidates: Set<RecordId>): Set<RecordId>

    /** How many records [RecordWriter.deleteExpired] would delete now, for the confirmation before it. */
    suspend fun countExpired(cutoff: Instant, zone: ZoneId): Int
}

/**
 * Changing records. Photos and audio clips are saved by the common services **before** [save], and deleted by them
 * **after** the delete calls, using the returned IDs, together with category links and drafts
 * (`claude/main/branches.md`).
 * Drafts are common (`DraftService` in `:core:data`), never part of the domain database.
 */
interface RecordWriter {
    /** Inserts or updates the record. The caller deletes its draft afterwards. */
    suspend fun save(record: Record)

    /** @return the IDs that were actually deleted */
    suspend fun delete(ids: Set<RecordId>): Set<RecordId>

    /**
     * Deletes records whose retention date (`DomainConfig.retentionDateField`, default `createdAt`) is before
     * [cutoff]. A `LocalDate` retention date counts from its start of day in [zone].
     *
     * @return the IDs that were deleted
     */
    suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId>

    /** Deletes every record ("Delete all data", `claude/data/data-lifecycle.md`). */
    suspend fun deleteAll()
}

/** How a restore treats existing data (`claude/data/data-lifecycle.md`). */
enum class RestoreMode { MERGE, REPLACE }

/**
 * The domain part of a full backup: a portable dump (JSON), never the raw database file
 * (`claude/data/data-lifecycle.md`). The caller owns the streams and the encrypted ZIP around them.
 */
interface DomainBackup {
    /** Version of the dump format written by [writeBackup]. */
    val backupSchemaVersion: Int

    suspend fun writeBackup(output: OutputStream)

    /** Restores a dump written with [schemaVersion] ≤ [backupSchemaVersion], in one transaction. */
    suspend fun restoreBackup(input: InputStream, schemaVersion: Int, mode: RestoreMode)
}
