package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OrphanSweepTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos() }
    private val audio by lazy { data.audio() }
    private val tasks by lazy { data.tasks(photos, audio) }
    private val locations by lazy { data.locations(photos) }
    private val sweep by lazy {
        OrphanSweep(
            photos,
            audio,
            data.itemCategories,
            data.itemContacts,
            data.taskLinks,
            data.locationLinks,
            data.drafts,
            tasks,
            locations,
            data.files,
            data.clock
        )
    }

    private fun source() = folder.newFile().withContent(byteArrayOf(1))

    @After
    fun tearDown() = data.close()

    @Test
    fun removesEverythingOfDeletedItems() = runBlocking {
        val kept = RecordId.random()
        val gone = RecordId.random()
        val category = data.categories.create("Tools")
        photos.add(Owner.item(kept), source(), PhotoMimeType.JPEG)
        photos.add(Owner.item(gone), source(), PhotoMimeType.JPEG)
        audio.add(Owner.item(gone), source(), 1.seconds)
        data.itemCategories.setCategories(gone, setOf(category.id))
        data.drafts.save(Owner.item(gone), isNew = false, valuesJson = "{}")

        val result = sweep.run(FakeRecords(existing = setOf(kept)))

        assertEquals(1, result.deletedOwners)
        assertEquals(1, photos.list(Owner.item(kept)).size)
        assertEquals(0, photos.list(Owner.item(gone)).size + audio.list(Owner.item(gone)).size)
        assertEquals(emptySet<String>(), data.itemCategories.categoriesOf(gone))
        assertNull(data.drafts.load(Owner.item(gone)))
        assertFalse(data.filesRoot.resolve("photos/$gone").exists())
    }

    @Test
    fun removesTaskLinksOfDeletedItemsAndKeepsTheTask() = runBlocking {
        val kept = RecordId.random()
        val gone = RecordId.random()
        val task = tasks.create(TaskInput("Check"))
        data.taskLinks.setItems(task.id, setOf(kept.value, gone.value))

        sweep.run(FakeRecords(existing = setOf(kept)))

        assertEquals(setOf(kept.value), data.taskLinks.itemsOf(task.id))
        assertTrue(tasks.get(task.id) != null)
    }

    @Test
    fun keepsDraftsOfNewItems() = runBlocking {
        val new = Owner.item(RecordId.random())
        data.drafts.save(new, isNew = true, valuesJson = "{}")

        sweep.run(FakeRecords(existing = emptySet()))

        assertTrue(data.drafts.load(new) != null)
    }

    @Test
    fun keepsAttachmentsOfNewItemsWithADraft() = runBlocking {
        val new = Owner.item(RecordId.random())
        data.drafts.save(new, isNew = true, valuesJson = "{}")
        photos.add(new, source(), PhotoMimeType.JPEG)
        audio.add(new, source(), 1.seconds)

        val result = sweep.run(FakeRecords(existing = emptySet()))

        assertEquals(0, result.deletedOwners)
        assertEquals(1, photos.list(new).size)
        assertEquals(1, audio.list(new).size)
    }

    @Test
    fun removesAttachmentsOfNewItemsOnceTheirDraftIsGone() = runBlocking {
        val new = Owner.item(RecordId.random())
        photos.add(new, source(), PhotoMimeType.JPEG)

        sweep.run(FakeRecords(existing = emptySet()))

        assertEquals(0, photos.list(new).size)
    }

    @Test
    fun removesAttachmentsOfMissingTasks() = runBlocking {
        val task = tasks.create(TaskInput("Fix the door"))
        val missing = Owner.task(Validation.newId())
        photos.add(Owner.task(task.id), source(), PhotoMimeType.JPEG)
        photos.add(missing, source(), PhotoMimeType.JPEG)

        val result = sweep.run(FakeRecords(existing = emptySet()))

        assertEquals(1, result.deletedOwners)
        assertEquals(1, photos.list(Owner.task(task.id)).size)
        assertEquals(0, photos.list(missing).size)
    }

    @Test
    fun removesWhatIsLeftOfMissingLocationsAndLinksOfDeletedItems() = runBlocking {
        val gone = RecordId.random()
        val location = locations.create(LocationInput("Yard"))
        val missing = Owner.location(Validation.newId())
        photos.add(Owner.location(location.id), source(), PhotoMimeType.JPEG)
        photos.add(missing, source(), PhotoMimeType.JPEG)
        data.drafts.save(missing, isNew = false, valuesJson = "{}")
        data.locationLinks.setItems(location.id, setOf(gone.value))

        val result = sweep.run(FakeRecords(existing = emptySet()))

        assertEquals(2, result.deletedOwners)
        assertEquals(1, photos.list(Owner.location(location.id)).size)
        assertEquals(0, photos.list(missing).size)
        assertNull(data.drafts.load(missing))
        assertEquals(emptySet<String>(), data.locationLinks.itemsOf(location.id))
    }

    @Test
    fun removesOldFilesWithoutRowsButKeepsYoungOnes() = runBlocking {
        val owner = RecordId.random()
        val old = data.filesRoot.resolve("photos/$owner/old.jpg").withContent(byteArrayOf(1))
        old.setLastModified(System.currentTimeMillis() - OrphanSweep.GRACE.toMillis() - 1000)
        val young = data.filesRoot.resolve("audio/$owner/young.m4a").withContent(byteArrayOf(1))

        val result = sweep.run(FakeRecords(existing = emptySet()))

        assertEquals(1, result.deletedFiles)
        assertFalse(old.exists())
        assertFalse(old.parentFile!!.exists())
        assertTrue(young.exists())
    }
}
