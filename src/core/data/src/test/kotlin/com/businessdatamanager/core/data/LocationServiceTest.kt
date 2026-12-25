package com.businessdatamanager.core.data

import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocationServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val photos by lazy { data.photos() }
    private val locations by lazy { data.locations(photos) }

    @After
    fun tearDown() = data.close()

    private fun coordinates(latitude: String, longitude: String, time: Long = 0, accuracy: Int = 5) =
        Coordinates(BigDecimal(latitude), BigDecimal(longitude), accuracy, Instant.ofEpochMilli(time))

    private fun source() = folder.newFile().withContent(byteArrayOf(1))

    @Test
    fun keepsCoordinatesExactlyWithSixFractionDigits() = runBlocking {
        val later = coordinates("-33.8567844", "151.2152967", time = 2)
        val first = coordinates("90", "-180", time = 1)
        val location = locations.create(LocationInput("Yard", listOf(later, first)))

        val saved = locations.coordinatesOf(location.id)

        assertEquals(listOf("90.000000", "-33.856784"), saved.map { it.latitude.toPlainString() })
        assertEquals(listOf("-180.000000", "151.215297"), saved.map { it.longitude.toPlainString() })
        assertEquals(listOf(first.id, later.id), saved.map { it.id })
        assertEquals(later.takenAt, saved.last().takenAt)
        assertEquals(5, saved.last().accuracyMeters)
    }

    @Test
    fun anUpdateReplacesNameAndCoordinates() = runBlocking {
        val kept = coordinates("1", "2")
        val location = locations.create(LocationInput("Yard", listOf(kept, coordinates("3", "4"))))
        data.drafts.save(Owner.location(location.id), isNew = false, valuesJson = "{}")

        locations.update(location.id, LocationInput("North yard", listOf(kept)))

        assertEquals("North yard", locations.observeAll().first().single().name)
        assertEquals(listOf(kept.id), locations.coordinatesOf(location.id).map { it.id })
        assertNull(data.drafts.load(Owner.location(location.id)))
    }

    @Test
    fun rejectsWhatIsOutOfRange() {
        val bad = listOf(
            LocationInput(""),
            LocationInput("x".repeat(101)),
            LocationInput("a", listOf(coordinates("90.000001", "0"))),
            LocationInput("a", listOf(coordinates("0", "-180.000001"))),
            LocationInput("a", listOf(coordinates("0", "0", accuracy = 0))),
            LocationInput("a", List(LocationLimits.COORDINATES + 1) { coordinates("0", "0") })
        )
        bad.forEach { input ->
            assertThrows(IllegalArgumentException::class.java) { runBlocking { locations.create(input) } }
        }
        assertEquals(emptyList<Location>(), runBlocking { locations.observeAll().first() })
    }

    @Test
    fun deletingALocationKeepsTheLinkedRecords() = runBlocking {
        val contact = data.contacts.create(ContactInput("Ann"))
        val task = data.tasks(photos).create(TaskInput("Sweep"))
        val category = data.categories.create("Outside")
        val item = Validation.newId()
        val location = locations.create(LocationInput("Yard", listOf(coordinates("1", "2"))))
        photos.add(Owner.location(location.id), source(), PhotoMimeType.JPEG)
        val links = data.locationLinks
        links.setContacts(location.id, setOf(contact.id, Validation.newId()))
        links.setTasks(location.id, setOf(task.id, Validation.newId()))
        links.setCategories(location.id, setOf(category.id, Validation.newId()))
        links.setItems(location.id, setOf(item))
        assertEquals(setOf(contact.id), links.contactsOf(location.id))
        assertEquals(setOf(task.id), links.tasksOf(location.id))
        assertEquals(setOf(location.id), data.taskLinks.locationsOf(task.id))
        assertEquals(setOf(category.id), links.categoriesOf(location.id))
        assertEquals(3, locations.linkedRecords(location.id))

        locations.delete(location.id)

        assertNull(locations.get(location.id))
        assertEquals(0, locations.coordinatesOf(location.id).size + photos.list(Owner.location(location.id)).size)
        assertEquals(emptySet<String>(), links.itemIds())
        assertNotNull(data.contacts.get(contact.id))
        assertNotNull(data.tasks(photos).get(task.id))
        assertNotNull(data.categories.get(category.id))
    }

    @Test
    fun deletingALinkedRecordKeepsTheLocation() = runBlocking {
        val contact = data.contacts.create(ContactInput("Ann"))
        val task = data.tasks(photos).create(TaskInput("Sweep"))
        val location = locations.create(LocationInput("Yard"))
        data.locationLinks.setContacts(location.id, setOf(contact.id))
        data.locationLinks.setTasks(location.id, setOf(task.id))

        data.contacts.delete(contact.id)
        data.tasks(photos).delete(task.id)

        assertNotNull(locations.get(location.id))
        assertEquals(0, locations.linkedRecords(location.id))
    }
}
