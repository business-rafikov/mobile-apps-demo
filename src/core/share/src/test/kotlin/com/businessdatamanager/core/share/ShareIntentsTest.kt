package com.businessdatamanager.core.share

import android.content.Intent
import android.net.Uri
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareIntentsTest {
    private val intents = testIntents()
    private val uri = Uri.parse("content://sample/data.csv")
    private val file = File("data.csv")

    @Test
    fun everyIntentGrantsReadingTheFileOnly() {
        val shared = sharedFile(file)
        listOf(intents.send(shared), intents.toApp(shared, "com.whatsapp"), intents.toEmail(shared)).forEach {
            assertEquals(Intent.ACTION_SEND, it.action)
            assertEquals(CSV, it.type)
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, it.flags)
            assertEquals(uri, it.clipData?.getItemAt(0)?.uri)
            @Suppress("DEPRECATION") // The typed getter needs API 33.
            assertEquals(uri, it.getParcelableExtra(Intent.EXTRA_STREAM))
        }
        assertEquals("com.whatsapp", intents.toApp(shared, "com.whatsapp").`package`)
    }

    @Test
    fun onlyTheEmailCarriesTexts() {
        val shared = sharedFile(file, recipient = "name@example.com")
        val email = intents.toEmail(shared)
        assertEquals(Intent.ACTION_SENDTO, email.selector?.action)
        assertEquals("Subject", email.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals("Body", email.getStringExtra(Intent.EXTRA_TEXT))
        assertArrayEquals(arrayOf("name@example.com"), email.getStringArrayExtra(Intent.EXTRA_EMAIL))

        assertEquals(setOf(Intent.EXTRA_STREAM), intents.send(shared).extras?.keySet())
    }

    @Test
    fun aProtectedFileHasNoBody() {
        val email = intents.toEmail(sharedFile(file, isEncrypted = true))
        assertNull(email.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(email.hasExtra(Intent.EXTRA_EMAIL))
    }

    @Test
    fun onlyInstalledAppsAreOffered() {
        assertEquals(ShareApps(), intents.apps(CSV))

        installEmailApp("com.example.mail")
        installMessenger("com.whatsapp")
        installMessenger("com.whatsapp.w4b")
        installMessenger("org.thunderdog.challegram")
        val apps = intents.apps(CSV)
        assertTrue(apps.hasEmail)
        assertEquals(
            mapOf(
                MessengerTarget.WHATSAPP to listOf("com.whatsapp", "com.whatsapp.w4b"),
                MessengerTarget.TELEGRAM to listOf("org.thunderdog.challegram")
            ),
            apps.messengers.mapValues { (_, found) -> found.map { it.packageName } }
        )
        assertEquals("App of com.whatsapp", apps.messengers[MessengerTarget.WHATSAPP]?.first()?.label)
    }

    /** Android 11 and later hide an app that the manifest does not list. */
    @Test
    fun theManifestListsEveryTargetAndTheProvider() {
        val manifest = File("../../app/src/main/AndroidManifest.xml").readText()
        MessengerTarget.entries.flatMap { it.packages }.forEach {
            assertTrue(it, "<package android:name=\"$it\" />" in manifest)
        }
        assertTrue("android:authorities=\"\${applicationId}.fileprovider\"" in manifest)
        assertTrue("path=\"${ShareCache.DIRECTORY}/\"" in File("../../app/src/main/res/xml/file_paths.xml").readText())
    }
}
