package com.businessdatamanager.core.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.businessdatamanager.core.data.db.CommonDatabase
import com.businessdatamanager.core.data.db.PhotoEntity
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.data.storage.SqlCipherCopier
import com.businessdatamanager.core.data.storage.StoredAttachment
import java.time.Instant
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The database copies of the encryption migration (claude/features/storage-encryption.md), which need a device. */
@RunWith(AndroidJUnit4::class)
internal class SqlCipherCopierTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val key = ByteArray(32) { it.toByte() }
    private val copier = SqlCipherCopier()
    private val names = listOf("copier-plain.db", "copier-encrypted.db", "copier-plain-again.db")
    private val files = names.map(context::getDatabasePath)

    @After
    fun tearDown() = names.forEach { context.deleteDatabase(it) }

    private fun open(name: String, key: ByteArray? = null) =
        Room.databaseBuilder(context, CommonDatabase::class.java, name)
            .apply { key?.let { openHelperFactory(SupportOpenHelperFactory(it.copyOf())) } }
            .build()

    @Test
    fun roomOpensTheCopiesInBothDirections() = runBlocking {
        val (plain, encrypted, plainAgain) = files
        open(plain.name).apply {
            photos().insert(PhotoEntity(ID, "items", ID, "$ID.jpg", "image/jpeg", 0, false, Instant.EPOCH))
            close()
        }

        copier.copy(plain, null, encrypted, key)
        copier.markAttachments(encrypted, key, encrypted = true)
        assertEquals(
            listOf(StoredAttachment(AttachmentKind.PHOTO, ID, ID, "$ID.jpg", encrypted = true)),
            copier.attachments(encrypted, key)
        )
        assertFalse(encrypted.isPlain())
        open(encrypted.name, key).apply {
            assertTrue(photos().all().single().isEncrypted)
            close()
        }

        copier.copy(encrypted, key, plainAgain, null)
        assertTrue(plainAgain.isPlain())
        open(plainAgain.name).apply {
            assertEquals(ID, photos().all().single().id)
            close()
        }
    }

    private fun java.io.File.isPlain(): Boolean =
        inputStream().use { String(it.readNBytes(PLAIN_HEADER.length), Charsets.US_ASCII) } == PLAIN_HEADER

    private companion object {
        const val PLAIN_HEADER = "SQLite format 3"
        const val ID = "00000000-0000-4000-8000-000000000001"
    }
}
