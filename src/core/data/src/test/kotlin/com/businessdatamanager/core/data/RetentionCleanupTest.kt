package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordWriter
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetentionCleanupTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos() }
    private val audio by lazy { data.audio() }
    private val tasks by lazy { data.tasks(photos, audio) }
    private val sharing by lazy { SharingLogStore(data.system, data.clock) }
    private var compacted = 0

    private fun cleanup(expired: Set<RecordId>, kept: Set<RecordId>) = RetentionCleanup(
        records = FakeRecords(existing = kept),
        items = RecordDeleter(
            photos,
            audio,
            data.itemCategories,
            data.itemContacts,
            data.taskLinks,
            data.locationLinks,
            data.drafts,
            ExpiringRecords(expired)
        ),
        tasks = tasks,
        logs = ExpiredLogs(ExportLogStore(data.system, data.clock), sharing),
        sweep = OrphanSweep(
            photos,
            audio,
            data.itemCategories,
            data.itemContacts,
            data.taskLinks,
            data.locationLinks,
            data.drafts,
            tasks,
            data.locations(photos),
            data.files,
            data.clock
        ),
        compact = { compacted++ }
    )

    private fun source() = folder.newFile().withContent(byteArrayOf(1))

    private suspend fun log() = sharing.add(
        itemKind = SharedItemKind.BACKUP,
        target = ShareTarget.SAF,
        isViaChooser = false,
        targetPackage = null,
        mimeType = "application/zip",
        sizeBytes = 1,
        isEncrypted = false,
        exportId = null
    )

    private fun retention(deleteTasks: Boolean, before: Instant = data.clock.instant().plusSeconds(60)) =
        Retention(before, ZoneOffset.UTC, deleteTasks)

    @After
    fun tearDown() = data.close()

    @Test
    fun deletesExpiredItemsWithTheirPhotosAndTheLogsButNoTasks() = runBlocking {
        val gone = RecordId.random()
        val kept = RecordId.random()
        listOf(gone, kept).forEach { photos.add(Owner.item(it), source(), PhotoMimeType.JPEG) }
        val task = tasks.create(TaskInput("Check"))
        log()

        val deleted = cleanup(setOf(gone), setOf(kept)).run(retention(deleteTasks = false))

        assertEquals(ExpiredCount(items = 1, tasks = 0), deleted)
        assertEquals(0, photos.list(Owner.item(gone)).size)
        assertEquals(1, photos.list(Owner.item(kept)).size)
        assertTrue(tasks.get(task.id) != null)
        assertEquals(emptyList<SharingLogEntry>(), sharing.all())
        assertEquals("few rows", 0, compacted)
    }

    @Test
    fun tasksExpireOnlyWhenChosenAndOnlyOldOnes() = runBlocking {
        tasks.create(TaskInput("Check"))
        val cleanup = cleanup(emptySet(), emptySet())
        val past = data.clock.instant().minusSeconds(3600)

        assertEquals(0, cleanup.run(retention(deleteTasks = true, before = past)).tasks)
        assertEquals(1, tasks.countCreatedBefore(data.clock.instant().plusSeconds(60)))
        assertEquals(1, cleanup.run(retention(deleteTasks = true)).tasks)
        assertEquals(0, tasks.countCreatedBefore(data.clock.instant().plusSeconds(60)))
    }

    @Test
    fun keepingForeverRemovesOnlyWhatBelongsToNoRecord() = runBlocking {
        val orphan = RecordId.random()
        photos.add(Owner.item(orphan), source(), PhotoMimeType.JPEG)
        log()

        assertEquals(ExpiredCount(0, 0), cleanup(setOf(RecordId.random()), emptySet()).run(null))

        assertEquals(0, photos.list(Owner.item(orphan)).size)
        assertEquals(1, sharing.all().size)
    }

    @Test
    fun manyDeletedRecordsGiveTheirSpaceBack() = runBlocking {
        val expired = (0 until RetentionCleanup.MANY).map { RecordId.random() }.toSet()
        cleanup(expired, emptySet()).run(retention(deleteTasks = false))
        assertEquals(1, compacted)
    }
}

private class ExpiringRecords(private val expired: Set<RecordId>) : RecordWriter {
    override suspend fun save(record: Record) = error("unused")

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> = error("unused")

    override suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId> = expired

    override suspend fun deleteAll() = error("unused")
}
