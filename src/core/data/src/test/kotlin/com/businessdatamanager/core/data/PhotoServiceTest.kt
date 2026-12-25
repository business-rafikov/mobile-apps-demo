package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos(maxCount = 3) }
    private val record = Owner.item(RecordId.random())
    private val image = byteArrayOf(1, 2, 3, 4, 5)

    private fun source(bytes: ByteArray = image) = folder.newFile().withContent(bytes)

    private fun fileOf(photo: StoredPhoto) =
        data.filesRoot.resolve("photos/${photo.owner.id}/${photo.id}.${photo.mimeType.extension}")

    @After
    fun tearDown() = data.close()

    @Test
    fun storesPlainPhotosInOrder() = runBlocking {
        val first = photos.add(record, source(), PhotoMimeType.JPEG)
        val second = photos.add(record, source(), PhotoMimeType.WEBP)

        assertEquals(listOf(0, 1), photos.list(record).map { it.position })
        assertArrayEquals(image, fileOf(first).readBytes())
        assertTrue(fileOf(second).name.endsWith(".webp"))
        assertArrayEquals(image, photos.open(first.id).use { it.readBytes() })
    }

    @Test
    fun sourceFileIsLeftToTheCaller() = runBlocking {
        val source = source()
        photos.add(record, source, PhotoMimeType.JPEG)
        assertTrue(source.exists())
    }

    @Test
    fun encryptedPhotosAreUnreadableOnDisk() = runBlocking {
        data.encryption.encrypted = true
        val photo = photos.add(record, source(), PhotoMimeType.JPEG)

        assertFalse(fileOf(photo).readBytes().contentEquals(image))
        assertArrayEquals(image, photos.open(photo.id).use { it.readBytes() })
        assertTrue(data.database.photos().byId(photo.id)!!.isEncrypted)
    }

    @Test
    fun encryptedFilesAreBoundToTheirPhoto() = runBlocking {
        data.encryption.encrypted = true
        val a = photos.add(record, source(byteArrayOf(1)), PhotoMimeType.JPEG)
        val b = photos.add(record, source(byteArrayOf(2)), PhotoMimeType.JPEG)
        fileOf(a).copyTo(fileOf(b), overwrite = true)

        try {
            photos.open(b.id).use { it.readBytes() }
            fail("a swapped file must not decrypt")
        } catch (_: java.io.IOException) {
            // Expected: the associated data is the photo ID.
        }
    }

    @Test
    fun maximumCountIsEnforced() = runBlocking {
        repeat(3) { photos.add(record, source(), PhotoMimeType.JPEG) }
        try {
            photos.add(record, source(), PhotoMimeType.JPEG)
            fail("expected AttachmentLimitException")
        } catch (_: AttachmentLimitException) {
            assertEquals(3, photos.list(record).size)
        }
        // Another record has its own limit.
        photos.add(Owner.item(RecordId.random()), source(), PhotoMimeType.JPEG)
        Unit
    }

    @Test
    fun reorderAndDeleteKeepPositionsDense() = runBlocking {
        val (a, b, c) = List(3) { photos.add(record, source(), PhotoMimeType.JPEG) }
        photos.reorder(record, listOf(c.id, a.id, b.id))
        assertEquals(listOf(c.id, a.id, b.id), photos.list(record).map { it.id })

        photos.delete(a.id)
        assertEquals(listOf(c.id to 0, b.id to 1), photos.list(record).map { it.id to it.position })
        assertFalse(fileOf(a).exists())
    }

    @Test(expected = IllegalArgumentException::class)
    fun reorderNeedsExactlyTheRecordsPhotos() = runBlocking {
        val a = photos.add(record, source(), PhotoMimeType.JPEG)
        photos.reorder(record, listOf(a.id, a.id))
    }

    @Test
    fun deleteForOwnersRemovesRowsFilesAndFolders() = runBlocking {
        val photo = photos.add(record, source(), PhotoMimeType.JPEG)
        val other = photos.add(Owner.item(RecordId.random()), source(), PhotoMimeType.JPEG)

        photos.deleteForOwners(OwnerTable.ITEMS, setOf(record.id))
        assertEquals(emptyList<StoredPhoto>(), photos.list(record))
        assertFalse(fileOf(photo).parentFile!!.exists())
        assertTrue(fileOf(other).exists())
    }

    @Test(expected = AttachmentLimitException::class)
    fun contactsHaveNoPhotos() = runBlocking {
        photos.add(Owner.contact(Validation.newId()), source(), PhotoMimeType.JPEG)
        Unit
    }

    @Test
    fun tasksUseTheTaskLimitNotTheItemLimit() = runBlocking {
        val task = Owner.task(Validation.newId())
        repeat(4) { photos.add(task, source(), PhotoMimeType.JPEG) }
        assertEquals(4, photos.list(task).size)
    }
}
