package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.db.ExportLogEntity
import com.businessdatamanager.core.data.db.SharingLogEntity
import com.businessdatamanager.core.data.db.TermsAcceptanceEntity
import com.businessdatamanager.core.data.storage.SystemDatabaseSource
import com.businessdatamanager.core.model.export.ExportFormat
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Acceptances of the legal documents (`claude/data/system-db.md`, `terms_acceptance`), in the always-plain `system.db`:
 * kept by "Delete all data" and by the encrypted-data cleanup.
 */
class TermsAcceptanceStore internal constructor(private val source: SystemDatabaseSource, private val clock: Clock) {
    suspend fun record(docsVersion: String, language: String) {
        Validation.requireLength(docsVersion, Validation.MAX_DOCS_VERSION, "docsVersion")
        Validation.requireLength(language, Validation.MAX_LANGUAGE, "language")
        source.database().termsAcceptance().insert(
            TermsAcceptanceEntity(
                acceptedAt = clock.instant(),
                docsVersion = docsVersion,
                language = language,
                isAdultConfirmed = true
            )
        )
    }

    /** The current acceptance; `null` before the first one. */
    suspend fun latest(): TermsAcceptance? = source.database().termsAcceptance().latest()?.toModel()

    fun observeLatest(): Flow<TermsAcceptance?> = flow {
        source.database().termsAcceptance().observeLatest().map { it?.toModel() }.collect { emit(it) }
    }

    suspend fun history(): List<TermsAcceptance> = source.database().termsAcceptance().history().map { it.toModel() }

    private fun TermsAcceptanceEntity.toModel() = TermsAcceptance(acceptedAt, docsVersion, language, isAdultConfirmed)
}

/** Completed exports (`claude/features/export.md`, *Export log*; `claude/data/system-db.md`). Mandatory. */
class ExportLogStore internal constructor(private val source: SystemDatabaseSource, private val clock: Clock) {
    /** @return the new entry's ID, for the matching sharing-log entries */
    suspend fun add(format: ExportFormat, recordCount: Int, target: ShareTarget, isEncrypted: Boolean): String {
        require(recordCount >= 1) { "recordCount must be positive" }
        require(target != ShareTarget.OTHER) { "OTHER is never written" }
        val id = Validation.newId()
        source.database().exportLog().insert(
            ExportLogEntity(id, clock.instant(), format.name, recordCount, target.key, isEncrypted)
        )
        return id
    }

    fun observeAll(): Flow<List<ExportLogEntry>> = flow {
        source.database().exportLog().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    suspend fun all(): List<ExportLogEntry> = source.database().exportLog().all().map { it.toModel() }

    /** Retention cleanup (`claude/data/data-lifecycle.md`). @return deleted entries */
    suspend fun deleteOlderThan(cutoff: Instant): Int = source.database().exportLog().deleteOlderThan(cutoff)

    suspend fun deleteAll() = source.database().exportLog().deleteAll()

    private fun ExportLogEntity.toModel() = ExportLogEntry(
        id = id,
        exportedAt = exportedAt,
        format = ExportFormat.entries.firstOrNull { it.name == format } ?: ExportFormat.TXT,
        recordCount = recordCount,
        target = ShareTarget.fromKey(target),
        isEncrypted = isEncrypted
    )
}

/** Hand-overs of files to other apps (`claude/features/sharing.md`, *Sharing log*; `claude/data/system-db.md`). */
class SharingLogStore internal constructor(private val source: SystemDatabaseSource, private val clock: Clock) {
    @Suppress("LongParameterList") // One parameter per column of the entry (claude/data/common-db.md).
    suspend fun add(
        itemKind: SharedItemKind,
        target: ShareTarget,
        isViaChooser: Boolean,
        targetPackage: String?,
        mimeType: String,
        sizeBytes: Long,
        isEncrypted: Boolean,
        exportId: String?
    ) {
        require(itemKind != SharedItemKind.OTHER && target != ShareTarget.OTHER) { "OTHER is never written" }
        targetPackage?.let(Validation::requirePackage)
        Validation.requireLength(mimeType, Validation.MAX_MIME_TYPE, "mimeType")
        require(sizeBytes >= 0) { "sizeBytes must not be negative" }
        require((exportId != null) == (itemKind == SharedItemKind.EXPORT)) { "exportId only for exports" }
        exportId?.let { Validation.requireUuid(it, "exportId") }
        source.database().sharingLog().insert(
            SharingLogEntity(
                id = Validation.newId(),
                sharedAt = clock.instant(),
                itemKind = itemKind.key,
                target = target.key,
                isViaChooser = isViaChooser,
                targetPackage = targetPackage,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                isEncrypted = isEncrypted,
                exportId = exportId
            )
        )
    }

    fun observeAll(): Flow<List<SharingLogEntry>> = flow {
        source.database().sharingLog().observeAll().map { list -> list.map { it.toModel() } }.collect { emit(it) }
    }

    suspend fun all(): List<SharingLogEntry> = source.database().sharingLog().all().map { it.toModel() }

    suspend fun deleteOlderThan(cutoff: Instant): Int = source.database().sharingLog().deleteOlderThan(cutoff)

    suspend fun deleteAll() = source.database().sharingLog().deleteAll()

    private fun SharingLogEntity.toModel() = SharingLogEntry(
        id = id,
        sharedAt = sharedAt,
        itemKind = SharedItemKind.fromKey(itemKind),
        target = ShareTarget.fromKey(target),
        isViaChooser = isViaChooser,
        targetPackage = targetPackage,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        isEncrypted = isEncrypted,
        exportId = exportId
    )
}
