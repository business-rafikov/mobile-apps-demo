package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.model.field.messenger.MessengerContact
import com.businessdatamanager.core.model.field.messenger.MessengerService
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
class ContactServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val contacts by lazy { data.contacts }

    private fun username(id: String) = MessengerContact(ContactKind.USERNAME, id)

    @After
    fun tearDown() = data.close()

    @Test
    fun storesEveryMessengerColumn() = runBlocking {
        val messengers = mapOf(
            MessengerService.WHATSAPP to MessengerContact(ContactKind.PHONE, "+4930123456"),
            MessengerService.TELEGRAM to username("acme_support"),
            MessengerService.WECHAT to username("Acme_Shop"),
            MessengerService.FACEBOOK to username("acme.shop"),
            MessengerService.SNAPCHAT to username("acme-shop"),
            MessengerService.ZALO to username("AcmeShop"),
            MessengerService.LINE to username("acme"),
            MessengerService.KAKAOTALK to username("acme"),
            MessengerService.VIBER to username("AcmeShop"),
            MessengerService.DISCORD to username("acme_shop"),
            MessengerService.SLACK to MessengerContact(ContactKind.USERNAME, "U012AB345CD", workspace = "acme"),
            MessengerService.GENERAL to MessengerContact(ContactKind.USERNAME, "acme#1", messengerName = "Signal")
        )
        val created = contacts.create(ContactInput("ACME Ltd.", phone = "+4930123456", messengers = messengers))

        val loaded = contacts.get(created.id)!!
        assertEquals(messengers, loaded.messengers)
        assertEquals("+4930123456", loaded.phone)
        assertEquals("ACME Ltd.", loaded.name)
    }

    @Test
    fun rejectsInvalidValues() = runBlocking {
        fun invalid(input: ContactInput) = try {
            runBlocking { contacts.create(input) }
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue(invalid(ContactInput("")))
        assertTrue(invalid(ContactInput("x".repeat(101))))
        assertTrue(invalid(ContactInput("A", phone = "030123456")))
        // Telegram usernames need 4 characters; Facebook has no phone numbers.
        assertTrue(invalid(ContactInput("A", messengers = mapOf(MessengerService.TELEGRAM to username("abc")))))
        assertTrue(
            invalid(
                ContactInput(
                    "A",
                    messengers = mapOf(MessengerService.FACEBOOK to MessengerContact(ContactKind.PHONE, "+4930123456"))
                )
            )
        )
        // Slack needs its workspace; the messenger name belongs to MSG_GENERAL only.
        assertTrue(invalid(ContactInput("A", messengers = mapOf(MessengerService.SLACK to username("U012AB345CD")))))
        assertTrue(
            invalid(
                ContactInput(
                    "A",
                    messengers = mapOf(
                        MessengerService.LINE to MessengerContact(ContactKind.USERNAME, "acme", messengerName = "x")
                    )
                )
            )
        )
    }

    @Test
    fun deletingKeepsAssignedTasksWithoutAssignee() = runBlocking {
        val contact = contacts.create(ContactInput("Ann"))
        val tasks = data.tasks()
        val task = tasks.create(TaskInput("Call back", assigneeId = contact.id))
        assertEquals(1, contacts.assignedTaskCount(contact.id))

        contacts.delete(contact.id)

        assertNull(contacts.get(contact.id))
        assertNull(tasks.get(task.id)!!.assigneeId)
    }

    @Test
    fun saveDeletesTheDraft() = runBlocking {
        val id = Validation.newId()
        data.drafts.save(Owner.contact(id), isNew = true, valuesJson = "{}")

        contacts.create(ContactInput("Ann"), id)

        assertNull(data.drafts.load(Owner.contact(id)))
        assertFalse(contacts.assignedTaskCount(id) > 0)
    }
}
