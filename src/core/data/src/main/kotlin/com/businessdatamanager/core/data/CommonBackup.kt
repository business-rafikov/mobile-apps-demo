package com.businessdatamanager.core.data

import androidx.room.withTransaction
import com.businessdatamanager.core.data.backup.BackupDumpWriter
import com.businessdatamanager.core.data.backup.BackupImport
import com.businessdatamanager.core.data.backup.BackupRow
import com.businessdatamanager.core.data.backup.BackupTables
import com.businessdatamanager.core.data.backup.RestoredMedia
import com.businessdatamanager.core.data.backup.readBackupDump
import com.businessdatamanager.core.data.db.CommonDatabase
import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.StoredAttachment
import com.businessdatamanager.core.data.storage.SystemDatabaseSource
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.model.record.RestoredTimes
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * A stored photo or clip for a backup.
 *
 * @property entry its name inside the backup
 * @property size of the stored file in bytes
 * @property open the plain content; the caller closes it
 */
class BackupAttachment(val entry: String, val size: Long, val open: suspend () -> InputStream)

/** What a checked backup contains. */
interface BackupContents {
    /** The names of its photos and clips. */
    val entries: Set<String>
}

/** Reads the parts of an opened backup; the caller of a function closes its stream. */
interface BackupReader {
    fun dump(): InputStream

    fun attachment(entry: String): InputStream
}

/**
 * The common part of a backup (`claude/data/data-lifecycle.md`, *Backup & restore*): all common tables as a JSON dump,
 * and the photos and clips of every owner.
 */
interface CommonBackup {
    /** Version of the dump that [write] creates; a new version adds a reader for the old one. */
    val schemaVersion: Int

    /** About the size of the text parts: the stored databases, the domain's included. */
    fun databaseBytes(): Long

    /** Every photo and clip whose file exists. */
    suspend fun attachments(): List<BackupAttachment>

    /**
     * Writes the dump.
     *
     * @param entries the photos and clips the backup contains; others added meanwhile are left out
     */
    suspend fun write(output: OutputStream, entries: Set<String>)

    /**
     * Checks the whole dump without changing anything.
     *
     * @param exists whether the backup contains the file of a photo or clip; checked row by row, so that a made-up
     * dump cannot fill the memory with files that are not there
     * @throws IllegalArgumentException when it is malformed, a value breaks a rule or a file is missing
     */
    suspend fun check(dump: InputStream, exists: (entry: String) -> Boolean): BackupContents

    /**
     * Restores the common part around the domain's. The photo and audio files are stored first and removed again when
     * the restore fails or is cancelled; then all rows are written in one step that cannot be cancelled.
     *
     * @param contents what [check] returned for the same backup
     * @param onWriting called when the rows are about to be written
     * @param restoreItems restores the domain's part; when it fails, nothing of the common part is changed either
     * @return how many contacts lost their link to a phone contact (`claude/data/common-db.md`, *Copy from phone
     * contacts*)
     */
    suspend fun restore(
        reader: BackupReader,
        contents: BackupContents,
        mode: RestoreMode,
        onWriting: () -> Unit,
        restoreItems: suspend () -> Unit
    ): Int
}

/** The [CommonBackup] of `common.db`, `system.db` and the stored files. */
internal class StoredDataBackup(
    private val source: CommonDatabaseSource,
    private val system: SystemDatabaseSource,
    private val files: AttachmentFiles,
    private val encryption: StorageEncryptionState,
    private val databaseFiles: () -> List<File>,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: Clock = Clock.systemUTC()
) : CommonBackup {
    private class Checked(val files: Map<String, StoredAttachment>) : BackupContents {
        override val entries: Set<String> get() = files.keys
    }

    override val schemaVersion: Int = 1

    override fun databaseBytes(): Long = databaseFiles().sumOf { it.length() }

    override suspend fun attachments(): List<BackupAttachment> = withContext(dispatcher) {
        stored(source.database()).mapNotNull { attachment ->
            if (!attachment.file.exists()) return@mapNotNull null
            BackupAttachment(attachment.entry, attachment.file.length()) {
                files.open(
                    attachment.kind,
                    attachment.ownerId,
                    attachment.fileName,
                    attachment.id,
                    attachment.encrypted
                )
            }
        }
    }

    override suspend fun write(output: OutputStream, entries: Set<String>) {
        val common = source.database()
        val logs = system.database()
        common.withTransaction {
            val writer = BackupDumpWriter(output)
            BackupTables.common.forEach { table ->
                val kind = AttachmentKind.entries.firstOrNull { it.table == table.name }
                writer.table(common.openHelper.writableDatabase, table) { row ->
                    kind == null || kind.entry(BackupTables.fileName(kind, row)) in entries
                }
            }
            BackupTables.system.forEach { writer.table(logs.openHelper.readableDatabase, it) }
            writer.finish()
        }
    }

    override suspend fun check(dump: InputStream, exists: (entry: String) -> Boolean): BackupContents =
        withContext(dispatcher) {
            val found = HashMap<String, StoredAttachment>()
            val context = currentCoroutineContext()
            readBackupDump(dump) { table, row ->
                context.ensureActive()
                val kind = AttachmentKind.entries.firstOrNull { it.table == table.name } ?: return@readBackupDump
                val name = BackupTables.fileName(kind, row)
                require(exists(kind.entry(name))) { "Attachment missing in backup" }
                val attachment = StoredAttachment(
                    kind = kind,
                    id = row.getValue(BackupTables.ID) as String,
                    ownerId = row.getValue(BackupTables.OWNER_ID) as String,
                    fileName = name,
                    encrypted = false
                )
                require(found.put(kind.entry(name), attachment) == null) { "Duplicate attachment in backup" }
            }
            Checked(found)
        }

    override suspend fun restore(
        reader: BackupReader,
        contents: BackupContents,
        mode: RestoreMode,
        onWriting: () -> Unit,
        restoreItems: suspend () -> Unit
    ): Int = withContext(dispatcher) {
        val database = source.database()
        // The same photo is still the same file, in a replaced table too.
        val before = stored(database).associateBy { it.file }.filterKeys { it.exists() }
        val isEncrypted = encryption.isEncrypted()
        val written = ArrayList<StoredAttachment>()
        var isRestored = false
        try {
            (contents as Checked).files.filterValues { it.file !in before }.forEach { (entry, attachment) ->
                currentCoroutineContext().ensureActive()
                written += attachment
                files.store(attachment, isEncrypted) {
                    RestoredMedia.checked(attachment.fileName, reader.attachment(entry))
                }
            }
            onWriting()
            withContext(NonCancellable) {
                val rows = write(database, reader, mode, { row, kind -> encrypted(row, kind, before) ?: isEncrypted }) {
                    restoreItems()
                }
                isRestored = true
                deleteUnused(before.values + written, database)
                rows
            }
        } finally {
            if (!isRestored) deleteUnused(written, database)
        }
    }

    private suspend fun write(
        database: CommonDatabase,
        reader: BackupReader,
        mode: RestoreMode,
        isEncrypted: (BackupRow, AttachmentKind) -> Boolean,
        restoreItems: suspend () -> Unit
    ): Int {
        val logs = system.database()
        return database.withTransaction {
            logs.withTransaction {
                val rows = BackupImport(
                    database.openHelper.writableDatabase,
                    logs.openHelper.writableDatabase,
                    RestoredTimes(clock),
                    isEncrypted
                )
                if (mode == RestoreMode.REPLACE) rows.clear()
                reader.dump().use { readBackupDump(it, rows::add) }
                restoreItems()
                rows.droppedLinks
            }
        }
    }

    /** Whether the file of a restored row was already there encrypted; `null` when it was not there. */
    private fun encrypted(row: BackupRow, kind: AttachmentKind, before: Map<File, StoredAttachment>): Boolean? {
        val ownerId = row.getValue(BackupTables.OWNER_ID) as String
        return before[files.file(kind, ownerId, BackupTables.fileName(kind, row))]?.encrypted
    }

    /** Files no row refers to: of replaced photos and clips, or of a restore that failed. */
    private suspend fun deleteUnused(candidates: List<StoredAttachment>, database: CommonDatabase) =
        withContext(NonCancellable) {
            val used = stored(database).map { it.file }.toSet()
            candidates.filter { it.file !in used }.forEach { files.delete(it.kind, it.ownerId, it.fileName) }
        }

    private suspend fun stored(database: CommonDatabase): List<StoredAttachment> = database.photos().all().map {
        StoredAttachment(AttachmentKind.PHOTO, it.id, it.ownerId, it.fileName, it.isEncrypted)
    } + database.audio().all().map {
        StoredAttachment(AttachmentKind.AUDIO, it.id, it.ownerId, it.fileName, it.isEncrypted)
    }

    private val StoredAttachment.file: File get() = files.file(kind, ownerId, fileName)

    private val StoredAttachment.entry: String get() = kind.entry(fileName)

    private companion object {
        val AttachmentKind.table: String get() = directory

        fun AttachmentKind.entry(fileName: String) = "$directory/$fileName"
    }
}
