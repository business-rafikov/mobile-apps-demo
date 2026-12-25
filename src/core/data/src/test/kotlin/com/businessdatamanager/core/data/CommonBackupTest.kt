package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.field.messenger.MessengerService
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RestoreMode
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Backups of one generated device restored on another one. */
@RunWith(RobolectricTestRunner::class)
class CommonBackupTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val phone by lazy { TestData(folder.newFolder("phone")) }
    private val other by lazy { TestData(folder.newFolder("other")) }
    private val item = RecordId.random()

    @After
    fun tearDown() {
        phone.close()
        other.close()
    }

    private class Backup(var dump: ByteArray, val files: MutableMap<String, ByteArray>) : BackupReader {
        override fun dump(): InputStream = dump.inputStream()

        override fun attachment(entry: String): InputStream = files[entry]?.inputStream() ?: throw IOException(entry)

        fun edit(from: String, to: String) {
            val text = dump.decodeToString()
            assertTrue(text.contains(from))
            dump = text.replace(from, to).encodeToByteArray()
        }
    }

    private fun TestData.backup() = StoredDataBackup(source, system, files, encryption, databaseFiles = { emptyList() })

    private suspend fun TestData.create(): Backup {
        val files = backup().attachments().associate { it.entry to it.open().use(InputStream::readBytes) }
        val dump = ByteArrayOutputStream().also { backup().write(it, files.keys) }
        return Backup(dump.toByteArray(), files.toMutableMap())
    }

    private suspend fun TestData.restore(backup: Backup, mode: RestoreMode, items: suspend () -> Unit = {}): Int =
        backup().restore(backup, backup().check(backup.dump()) { true }, mode, onWriting = {
        }, restoreItems = items)

    private fun file(content: ByteArray) = folder.newFile().withContent(content)

    private fun TestData.contactsAt(time: String) =
        ContactService(source, drafts, Clock.fixed(Instant.parse(time), ZoneOffset.UTC))

    private suspend fun TestData.everything(): Task {
        val slack = MessengerContact(ContactKind.USERNAME, "U123ABC", workspace = "sample-team")
        val general = MessengerContact(ContactKind.PHONE, "+491701234567", messengerName = "Signal")
        val contact = contacts.create(
            ContactInput(
                "Müller \"Bau\"",
                "+4915112345678",
                mapOf(MessengerService.SLACK to slack, MessengerService.GENERAL to general),
                "key-1"
            )
        )
        val group = groups.create("Sellers", GroupType.SELLERS)
        groups.setGroups(contact.id, setOf(group.id))
        val main = categories.create("Tools")
        val sub = categories.create("Drills", main.id)
        itemCategories.setCategories(item, setOf(sub.id))
        itemContacts.setContacts(item.value, setOf(contact.id))
        val taken = Instant.parse("2026-01-02T03:04:05Z")
        val location = locations().create(
            LocationInput("Site", listOf(Coordinates("52.5".toBigDecimal(), "-13.4".toBigDecimal(), 5, taken)))
        )
        val task = tasks().create(
            TaskInput("Check", "a\nb", assigneeId = contact.id, cost = "12.50".toBigDecimal(), deadlineAt = taken)
        )
        taskLinks.setContacts(task.id, setOf(contact.id))
        taskLinks.setItems(task.id, setOf(item.value))
        locationLinks.setItems(location.id, setOf(item.value))
        locationLinks.setTasks(location.id, setOf(task.id))
        locationLinks.setContacts(location.id, setOf(contact.id))
        locationLinks.setCategories(location.id, setOf(sub.id))
        photos().add(Owner.item(item), file(MediaSamples.jpeg(1)), PhotoMimeType.JPEG)
        photos().add(Owner.item(item), file(MediaSamples.webp(2)), PhotoMimeType.WEBP)
        audio().add(Owner.task(task.id), file(MediaSamples.mp4(3)), 5.seconds)
        val export = ExportLogStore(system, clock).add(ExportFormat.CSV, 3, ShareTarget.EMAIL, isEncrypted = false)
        SharingLogStore(system, clock)
            .add(SharedItemKind.EXPORT, ShareTarget.EMAIL, false, "com.example.mail", "text/csv", 10, false, export)
        return task
    }

    @Test
    fun everythingComesBackOnAnotherDevice() = runBlocking {
        phone.encryption.encrypted = true
        val task = phone.everything().let { phone.tasks().get(it.id) }
        val backup = phone.create()

        assertEquals(0, other.restore(backup, RestoreMode.REPLACE))

        assertEquals(backup.dump.decodeToString(), other.create().dump.decodeToString())
        assertEquals(task, other.tasks().get(checkNotNull(task).id))
        val photos = other.photos().list(Owner.item(item))
        assertEquals(listOf(PhotoMimeType.JPEG, PhotoMimeType.WEBP), photos.map { it.mimeType })
        assertArrayEquals(MediaSamples.webp(2), other.photos().open(photos[1].id).use { it.readBytes() })
        // Stored as the other device stores its files: not encrypted there.
        assertFalse(other.database.photos().all().any { it.isEncrypted })
    }

    @Test
    fun replacingRemovesTheOldDataButKeepsDraftsWithTheirPhotos() = runBlocking {
        phone.everything()
        val backup = phone.create()
        val draft = RecordId.random()
        val old = RecordId.random()
        other.contacts.create(ContactInput("Old"))
        other.photos().add(Owner.item(old), file(MediaSamples.jpeg(8)), PhotoMimeType.JPEG)
        val kept = other.photos().add(Owner.item(draft), file(MediaSamples.jpeg(9)), PhotoMimeType.JPEG)
        other.drafts.save(Owner.item(draft), isNew = true, valuesJson = "{}")

        other.restore(backup, RestoreMode.REPLACE)

        assertEquals(listOf("Müller \"Bau\""), other.contacts.observeAll().first().map { it.name })
        assertEquals(listOf(kept.id), other.photos().list(Owner.item(draft)).map { it.id })
        assertFalse(other.filesRoot.resolve("photos/$old").exists())
        assertTrue(other.drafts.load(Owner.item(draft)) != null)
    }

    @Test
    fun mergingKeepsTheLaterChangeOfEachRow() = runBlocking {
        val id = Validation.newId()
        val changed = Validation.newId()
        phone.contactsAt("2026-01-02T00:00:00Z").create(ContactInput("From backup"), id)
        phone.contactsAt("2026-01-02T00:00:00Z").create(ContactInput("Old"), changed)
        val group = other.groups.create("Mine")
        other.contactsAt("2026-01-01T00:00:00Z").create(ContactInput("Before", "+4915112345678"), id)
        other.groups.setGroups(id, setOf(group.id))
        other.contactsAt("2026-01-03T00:00:00Z").create(ContactInput("Newer"), changed)

        other.restore(phone.create(), RestoreMode.MERGE)

        val merged = other.contacts.get(id)
        assertEquals("From backup", merged?.name)
        assertNull(merged?.phone)
        assertEquals("Newer", other.contacts.get(changed)?.name)
        // The link of the changed contact is still there.
        assertEquals(setOf(group.id), other.groups.groupsOf(id))
    }

    @Test
    fun mergingTwiceChangesNothingMore() = runBlocking {
        phone.everything()
        val backup = phone.create()
        other.restore(backup, RestoreMode.MERGE)
        val once = other.create().dump.decodeToString()

        other.restore(backup, RestoreMode.MERGE)

        assertEquals(once, other.create().dump.decodeToString())
        assertEquals(2, other.files.listAll(AttachmentKind.PHOTO).size)
    }

    @Test
    fun theSameGroupIsNotAddedTwice() = runBlocking {
        val contact = phone.contacts.create(ContactInput("A"))
        phone.groups.setGroups(contact.id, setOf(phone.groups.create("Sellers", GroupType.SELLERS).id))
        val existing = other.groups.create("Sellers", GroupType.SELLERS)

        other.restore(phone.create(), RestoreMode.MERGE)

        assertEquals(listOf(existing), other.groups.observeAll().first())
        assertEquals(setOf(existing.id), other.groups.groupsOf(contact.id))
    }

    @Test
    fun aPhoneContactStaysLinkedToOneContactOnly() = runBlocking {
        val restored = phone.contacts.create(ContactInput("A", deviceContactKey = "key-1"))
        val existing = other.contacts.create(ContactInput("B", deviceContactKey = "key-1"))

        assertEquals(1, other.restore(phone.create(), RestoreMode.MERGE))

        assertEquals(existing.id, other.contacts.byDeviceContactKey("key-1")?.id)
        assertEquals("A", other.contacts.get(restored.id)?.name)
    }

    @Test
    fun aSubcategoryOfAFormerMainCategoryBecomesAMainCategory() = runBlocking {
        val main = phone.categories.create("Tools")
        val sub = phone.categories.create("Drills", main.id)
        val top = other.categories.create("Top")
        other.categories.create("Tools", top.id, main.id)

        other.restore(phone.create(), RestoreMode.MERGE)

        val restored = other.categories.observeAll().first().single { it.id == sub.id }
        assertNull(restored.parentId)
    }

    @Test
    fun aFailureInTheItemsChangesNothing() = runBlocking {
        phone.everything()
        val backup = phone.create()
        other.contacts.create(ContactInput("Mine"))
        val before = other.create().dump.decodeToString()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                other.restore(backup, RestoreMode.REPLACE) { throw IllegalArgumentException("invalid item") }
            }
        }

        assertEquals(before, other.create().dump.decodeToString())
        assertFalse(other.filesRoot.walk().any { it.isFile })
    }

    @Test
    fun aMissingPhotoFileChangesNothing() = runBlocking {
        phone.everything()
        val backup = phone.create()
        backup.files.remove(backup.files.keys.last())

        assertThrows(IOException::class.java) { runBlocking { other.restore(backup, RestoreMode.MERGE) } }

        assertEquals(emptyList<Contact>(), other.contacts.observeAll().first())
        assertFalse(other.filesRoot.walk().any { it.isFile })
    }

    @Test
    fun aChangeInTheFutureDoesNotWinAgainstLaterOnes() = runBlocking {
        val id = Validation.newId()
        phone.contactsAt("2150-01-01T00:00:00Z").create(ContactInput("From the future"), id)

        other.restore(phone.create(), RestoreMode.MERGE)
        assertEquals("From the future", other.contacts.get(id)?.name)

        other.contactsAt("2140-01-01T00:00:00Z").update(id, ContactInput("Changed later"))
        other.restore(phone.create(), RestoreMode.MERGE)
        assertEquals("Changed later", other.contacts.get(id)?.name)
    }

    @Test
    fun invalidValuesAreRefused() = runBlocking {
        phone.everything()
        listOf(
            "+4915112345678" to "tel",
            "\"cost\":\"12.50\"" to "\"cost\":\"1e9\"",
            "\"latitude\":\"52.500000\"" to "\"latitude\":\"152.500000\"",
            item.value to "../../databases",
            "image/jpeg" to "text/html",
            "\"deadline_at\":" to "\"deadline_at\":-9",
            "\"is_done\":0" to "\"is_done\":2",
            "\"severity\"" to "\"other\"",
            "\"categories\"" to "\"unknown\"",
            "{\"groups\":[" to "{\"groups\":[["
        ).forEach { (from, to) ->
            val backup = phone.create().apply { edit(from, to) }
            assertThrows(from, IllegalArgumentException::class.java) {
                runBlocking { other.backup().check(backup.dump(), backup.files::containsKey) }
            }
        }
        val truncated = phone.create().run { dump.copyOf(dump.size / 2) }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { other.backup().check(truncated.inputStream()) { true } }
        }
        Unit
    }

    @Test
    fun aPhotoWithoutItsFileIsLeftOut() = runBlocking {
        phone.photos().add(Owner.item(item), file(MediaSamples.jpeg(1)), PhotoMimeType.JPEG)
        phone.filesRoot.deleteRecursively()

        val backup = phone.create()

        assertEquals(emptySet<String>(), backup.files.keys)
        assertEquals(emptySet<String>(), other.backup().check(backup.dump(), backup.files::containsKey).entries)
    }

    @Test
    fun aListedPhotoThatIsNotInTheBackupIsRefused() = runBlocking {
        phone.photos().add(Owner.item(item), file(MediaSamples.jpeg(1)), PhotoMimeType.JPEG)
        val backup = phone.create()
        assertEquals(1, other.backup().check(backup.dump()) { true }.entries.size)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { other.backup().check(backup.dump()) { false } }
        }
        Unit
    }

    @Test
    fun foreignFilesAreCleanedOrRefused() = runBlocking {
        phone.photos().add(Owner.item(item), file(MediaSamples.jpeg(1)), PhotoMimeType.JPEG)
        val backup = phone.create()
        val entry = backup.files.keys.single()
        backup.files[entry] = MediaSamples.jpeg(1, metadata = true)
        other.restore(backup, RestoreMode.MERGE)
        val stored = other.photos().list(Owner.item(item)).single()
        assertArrayEquals(MediaSamples.jpeg(1), other.photos().open(stored.id).use { it.readBytes() })

        backup.files[entry] = "<html>".toByteArray()
        other.filesRoot.deleteRecursively()
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { other.restore(backup, RestoreMode.MERGE) }
        }
        assertFalse(other.filesRoot.walk().any { it.isFile })
    }
}
