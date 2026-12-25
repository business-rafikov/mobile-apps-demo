package com.businessdatamanager.core.data.recovery

import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.MigrationStore
import com.businessdatamanager.core.data.storage.WipeStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The stored data of "Delete all data" (`claude/data/data-lifecycle.md`). The confirmed request is recorded and carried
 * out at the next app start, before anything opens a database, so an interrupted run is repeated until it is complete.
 *
 * @param deleteLogs deletes the export and sharing logs; the terms acceptance beside them stays
 * @param folders other folders with stored data, such as unfinished copies of an encryption migration
 */
class StoredDataWipe internal constructor(
    private val requests: WipeStore,
    private val storage: MigrationStore,
    private val files: AttachmentFiles,
    private val keys: RecoveryKeys,
    private val databaseFiles: () -> List<File>,
    private val folders: List<File>,
    private val deleteLogs: suspend () -> Unit
) {
    suspend fun request() = requests.setWipeRequested(true)

    suspend fun isRequested(): Boolean = requests.isWipeRequested()

    /** @throws IOException when a file could not be deleted; it can be run again */
    suspend fun run() = withContext(Dispatchers.IO) {
        databaseFiles().forEach { it.delete() }
        AttachmentKind.entries.forEach(files::deleteAll)
        folders.forEach { it.deleteRecursively() }
        val left = databaseFiles() + files.roots() + folders
        if (left.any { it.exists() }) throw IOException("Stored data could not be deleted")
        deleteLogs()
        keys.deleteKeysAndSecrets()
        storage.save(pending = null, encrypted = false)
    }

    /** Everything is deleted, also what other modules keep. */
    suspend fun finish() = requests.setWipeRequested(false)
}
