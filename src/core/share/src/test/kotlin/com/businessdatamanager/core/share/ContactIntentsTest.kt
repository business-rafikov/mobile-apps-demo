package com.businessdatamanager.core.share

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The links to the developer (claude/features/developer-contacts.md). */
@RunWith(RobolectricTestRunner::class)
class ContactIntentsTest {
    private val contacts = ContactIntents.contacts("acme.support", "acme_support", "support@example.com")

    private fun intent(channel: DeveloperChannel) =
        ContactIntents.intent(contacts.single { it.channel == channel }, "Subject")

    @Test
    fun theMessengersGetOnlyTheirLink() {
        val links = mapOf(
            DeveloperChannel.WHATSAPP to "https://wa.me/acme.support",
            DeveloperChannel.TELEGRAM to "https://t.me/acme_support"
        )
        links.forEach { (channel, link) ->
            val intent = intent(channel)
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(link, intent.dataString)
            assertNull(intent.extras)
            assertNull(intent.`package`)
        }
    }

    @Test
    fun theEmailHasOnlyASubject() {
        val email = intent(DeveloperChannel.EMAIL)
        assertEquals(Intent.ACTION_SENDTO, email.action)
        assertEquals("mailto", email.data?.scheme)
        assertEquals("support@example.com", email.data?.schemeSpecificPart)
        assertEquals(setOf(Intent.EXTRA_SUBJECT), email.extras?.keySet())
        assertEquals("Subject", email.getStringExtra(Intent.EXTRA_SUBJECT))
    }

    @Test
    fun aContactWithoutAValueIsLeftOut() {
        assertEquals(
            listOf("@acme_support", "support@example.com"),
            ContactIntents.contacts("", "acme_support", "support@example.com").map { it.label }
        )
        assertEquals(DeveloperChannel.entries, contacts.map { it.channel })
    }

    @Test
    fun aNameCannotChangeTheHost() {
        val contact = DeveloperContact(DeveloperChannel.TELEGRAM, "../evil.example/x?y#z")
        val uri = ContactIntents.intent(contact, "").data
        assertEquals("t.me", uri?.host)
        assertEquals(listOf("../evil.example/x?y#z"), uri?.pathSegments)
        assertNull(uri?.query)
    }
}
