package com.businessdatamanager.core.data

import androidx.room.Room
import com.businessdatamanager.core.data.db.CommonDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GroupServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val groups by lazy { data.groups }

    @After
    fun tearDown() = data.close()

    @Test
    fun theDefaultGroupsAreCreatedWithTheDatabaseInTypeOrder() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), CommonDatabase::class.java)
            .addCallback(DefaultGroups { type -> "Label ${type.key}" })
            .allowMainThreadQueries()
            .build()
        val stored = database.groups().observeAll().first()
        database.close()

        assertEquals(GroupType.entries.map { it.key }, stored.map { it.type })
        assertEquals("Label sellers", stored.first().name)
    }

    @Test
    fun createUpdateAndDelete() = runBlocking {
        val group = groups.create("Night shift")
        assertEquals(GroupType.OTHERS, group.type)

        groups.update(group.id, "Day shift", GroupType.WORKERS)
        assertEquals(Group(group.id, "Day shift", GroupType.WORKERS), groups.get(group.id))

        groups.delete(group.id)
        assertNull(groups.get(group.id))
    }

    @Test
    fun membershipsAreReplacedAndGoWithTheirGroup() = runBlocking {
        val contact = data.contacts.create(ContactInput("Ann"))
        val sellers = groups.create("Sellers", GroupType.SELLERS)
        val buyers = groups.create("Buyers", GroupType.BUYERS)

        groups.setGroups(contact.id, setOf(sellers.id, buyers.id, "gone"))
        assertEquals(setOf(sellers.id, buyers.id), groups.groupsOf(contact.id))
        assertEquals(1, groups.memberCount(sellers.id))
        assertEquals(mapOf(contact.id to setOf(sellers.id, buyers.id)), groups.observeMemberships().first())

        groups.delete(sellers.id)
        assertEquals(setOf(buyers.id), groups.groupsOf(contact.id))
        data.contacts.delete(contact.id)
        assertEquals(0, groups.memberCount(buyers.id))
    }

    @Test
    fun anUnknownTypeKeyReadsAsOthers() {
        assertEquals(GroupType.OTHERS, GroupType.fromKey("partners"))
    }

    @Test
    fun itemContactsAreReplacedAndGoWithTheirContact() = runBlocking {
        val ann = data.contacts.create(ContactInput("Ann"))
        val bob = data.contacts.create(ContactInput("Bob"))
        val item = java.util.UUID.randomUUID().toString()

        data.itemContacts.setContacts(item, setOf(ann.id, bob.id, "gone"))
        assertEquals(setOf(ann.id, bob.id), data.itemContacts.contactsOf(item))
        assertEquals(ContactDeletionImpact(0, relatedTasks = 0, relatedItems = 1), data.contacts.deletionImpact(ann.id))

        data.contacts.delete(ann.id)
        assertEquals(setOf(bob.id), data.itemContacts.contactsOf(item))
        data.itemContacts.deleteForItems(setOf(item))
        assertTrue(data.itemContacts.contactsOf(item).isEmpty())
    }

    @Test
    fun aPhoneContactKeyLinksOneContactOnly() = runBlocking {
        val first = data.contacts.create(ContactInput("Ann", deviceContactKey = "lookup-1"))
        val second = data.contacts.create(ContactInput("Ann again", deviceContactKey = "lookup-1"))
        val tooLong = data.contacts.create(ContactInput("Bob", deviceContactKey = "k".repeat(1_001)))

        assertEquals("lookup-1", first.deviceContactKey)
        assertNull(second.deviceContactKey)
        assertNull(tooLong.deviceContactKey)
        assertEquals(first.id, data.contacts.byDeviceContactKey("lookup-1")?.id)
        assertEquals(
            "lookup-1",
            data.contacts.update(first.id, ContactInput("Ann", deviceContactKey = "lookup-1")).deviceContactKey
        )
    }
}
