package com.businessdatamanager.core.export.backup

import com.businessdatamanager.core.data.BackupContents
import com.businessdatamanager.core.data.CommonBackup
import com.businessdatamanager.core.data.FreeSpace
import com.businessdatamanager.core.export.ExportRunner
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.model.record.DomainBackup
import com.businessdatamanager.core.share.ShareCache
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The backup between the steps of a restore: its private copy and what the check found in it. */
internal class RestoreSource(
    private val cache: ShareCache,
    private val common: CommonBackup,
    private val domain: DomainBackup,
    private val freeSpace: FreeSpace
) {
    /** A backup that can be restored. */
    class Checked(val archive: BackupArchive, val manifest: BackupManifest, val contents: BackupContents)

    var archive: BackupArchive? = null
        private set
    var checked: Checked? = null
        private set

    /**
     * @throws IllegalArgumentException when it is not a ZIP
     * @throws IOException when it cannot be read or would fill the storage
     */
    suspend fun open(source: () -> InputStream?): BackupArchive {
        forget()
        return BackupArchive(copy(source)).also { archive = it }
    }

    /** @throws IllegalArgumentException when it is not a complete backup of this app */
    suspend fun check(archive: BackupArchive): RestoreState {
        val manifest = archive.manifest()
        require(manifest.domainId == DomainProperties.DOMAIN_ID) { "Backup of another app" }
        val isNewer = manifest.commonVersion > common.schemaVersion ||
            manifest.domainVersion > domain.backupSchemaVersion
        if (isNewer) return RestoreState.Idle(RestoreProblem.NEWER)
        require(BackupEntries.ITEMS in archive) { "Incomplete backup" }
        val contents = archive.dump().use { dump -> common.check(dump) { it in archive } }
        checked = Checked(archive, manifest, contents)
        return RestoreState.Checked(manifest.createdAt)
    }

    fun forget() {
        archive?.password?.fill('\u0000')
        archive = null
        checked = null
        cache.file(COPY).delete()
    }

    private suspend fun copy(source: () -> InputStream?): File {
        val context = currentCoroutineContext()
        val copy = cache.file(COPY)
        val input = source() ?: throw IOException("no content")
        input.use { from ->
            copy.outputStream().use { to ->
                val buffer = ByteArray(BUFFER)
                var read = from.read(buffer)
                val space = SpaceCheck()
                while (read >= 0) {
                    context.ensureActive()
                    space.beforeWriting(read)
                    to.write(buffer, 0, read)
                    read = from.read(buffer)
                }
            }
        }
        return copy
    }

    /** Looks at the free space only now and then, because asking takes time. */
    private inner class SpaceCheck {
        private var unchecked = CHECK_EVERY

        fun beforeWriting(bytes: Int) {
            unchecked += bytes
            if (unchecked < CHECK_EVERY) return
            if (freeSpace.bytes() < ExportRunner.MARGIN) throw IOException("not enough space")
            unchecked = 0
        }
    }

    private companion object {
        const val COPY = "restore.tmp"
        const val BUFFER = 64 * 1024

        /** Bytes between two looks at the free space, which is always larger than this. */
        const val CHECK_EVERY = 4 * 1024 * 1024
    }
}
