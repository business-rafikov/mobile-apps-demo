package com.businessdatamanager.core.share

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri

/** How the user can reach the developer (`claude/features/developer-contacts.md`). */
enum class DeveloperChannel { WHATSAPP, TELEGRAM, EMAIL }

/** @property value the configured user name (without `@`) or email address */
data class DeveloperContact(val channel: DeveloperChannel, val value: String) {
    /** As shown and copied. */
    val label: String get() = if (channel == DeveloperChannel.EMAIL) value else "@$value"
}

/** The links that leave the app without a file: the developer's contacts and web pages. No package is ever set. */
object ContactIntents {
    /** @param whatsapp empty = the developer has no WhatsApp contact, which is then left out */
    fun contacts(whatsapp: String, telegram: String, email: String): List<DeveloperContact> = listOf(
        DeveloperContact(DeveloperChannel.WHATSAPP, whatsapp),
        DeveloperContact(DeveloperChannel.TELEGRAM, telegram),
        DeveloperContact(DeveloperChannel.EMAIL, email)
    ).filter { it.value.isNotEmpty() }

    /** @param subject of an email; the messengers get only the link */
    fun intent(contact: DeveloperContact, subject: String): Intent = when (contact.channel) {
        DeveloperChannel.WHATSAPP -> Intent(Intent.ACTION_VIEW, link("wa.me", contact.value))

        DeveloperChannel.TELEGRAM -> Intent(Intent.ACTION_VIEW, link("t.me", contact.value))

        DeveloperChannel.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", contact.value, null))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
    }

    /** Opens a web page in the browser; the app itself has no network access. */
    fun web(url: String): Intent = Intent(Intent.ACTION_VIEW, url.toUri())

    private fun link(host: String, name: String): Uri =
        Uri.Builder().scheme("https").authority(host).appendPath(name).build()
}
