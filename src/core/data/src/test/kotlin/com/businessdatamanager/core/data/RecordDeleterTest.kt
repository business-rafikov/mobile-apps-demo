package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordWriter
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecordDeleterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos() }
    private val audio by lazy { data.audio() }

    private fun deleter(store: RecordWriter = DeletingRecords(existing = emptySet())) = RecordDeleter(
        photos,
        audio,
        data.itemCategories,
        data.itemContacts,
        data.taskLinks,
        data.locationLinks,
        data.drafts,
        store
    )

    private fun source() = folder.newFile().withContent(byteArrayOf(1))

    @After
    fun tearDown() = data.close()

    @Test
    fun deletesEverythingCommonOfTheDeletedItemsOnly() = runBlocking {
        val gone = RecordId.random()
        val kept = RecordId.random()
        val missing = RecordId.random()
        val category = data.categories.create("Tools")
        val task = data.tasks(photos, audio).create(TaskInput("Check"))
        data.taskLinks.setItems(task.id, setOf(gone.value, kept.value))
        val location = data.locations(photos).create(LocationInput("Yard"))
        data.locationLinks.setItems(location.id, setOf(gone.value, kept.value))
        for (id in listOf(gone, kept, missing)) {
            photos.add(Owner.item(id), source(), PhotoMimeType.JPEG)
            data.itemCategories.setCategories(id, setOf(category.id))
            data.drafts.save(Owner.item(id), isNew = false, valuesJson = "{}")
        }
        audio.add(Owner.item(gone), source(), 1.seconds)
        val store = DeletingRecords(existing = setOf(gone, kept))

        val deleted = deleter(store).delete(setOf(gone, missing))

        assertEquals(setOf(gone), deleted)
        assertEquals(0, photos.list(Owner.item(gone)).size + audio.list(Owner.item(gone)).size)
        assertEquals(emptySet<String>(), data.itemCategories.categoriesOf(gone))
        assertEquals(setOf(kept.value), data.taskLinks.itemsOf(task.id))
        assertEquals(setOf(kept.value), data.locationLinks.itemsOf(location.id))
        assertNull(data.drafts.load(Owner.item(gone)))
        // What the domain did not delete stays; the orphan sweep decides about it.
        assertEquals(1, photos.list(Owner.item(missing)).size)
        assertNotNull(data.drafts.load(Owner.item(missing)))
        assertEquals(1, photos.list(Owner.item(kept)).size)
    }

    @Test
    fun countsPhotosAndClips() = runBlocking {
        val id = RecordId.random()
        photos.add(Owner.item(id), source(), PhotoMimeType.JPEG)
        photos.add(Owner.item(id), source(), PhotoMimeType.JPEG)
        audio.add(Owner.item(id), source(), 1.seconds)

        assertEquals(RecordDeletionImpact(photos = 2, clips = 1), deleter().impact(id))
    }

    @Test
    fun deletingNothingCallsNothing() = runBlocking {
        assertEquals(emptySet<RecordId>(), deleter().delete(emptySet()))
    }
}

/** Deletes only the IDs it knows; nothing else of the writer is used. */
private class DeletingRecords(existing: Set<RecordId>) : RecordWriter {
    private val ids = existing.toMutableSet()

    override suspend fun save(record: Record) = error("unused")

    override suspend fun delete(ids: Set<RecordId>): Set<RecordId> {
        check(ids.isNotEmpty())
        return (ids intersect this.ids).also { this.ids -= it }
    }

    override suspend fun deleteExpired(cutoff: Instant, zone: ZoneId): Set<RecordId> = error("unused")

    override suspend fun deleteAll() = error("unused")
}
