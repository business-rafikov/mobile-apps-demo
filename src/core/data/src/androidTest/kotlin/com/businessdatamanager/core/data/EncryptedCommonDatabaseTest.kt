package com.businessdatamanager.core.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.businessdatamanager.core.data.db.CommonDatabase
import com.businessdatamanager.core.data.db.PhotoEntity
import java.security.SecureRandom
import java.time.Instant
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** SQLCipher's native library only runs on a device (claude/features/storage-encryption.md). */
@RunWith(AndroidJUnit4::class)
internal class EncryptedCommonDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)

    init {
        System.loadLibrary("sqlcipher")
    }

    private fun open(): CommonDatabase = Room.databaseBuilder(context, CommonDatabase::class.java, NAME)
        .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
        .build()

    @After
    fun tearDown() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun encryptedDatabaseRoundTripsAndHasNoPlainHeader() = runBlocking {
        open().apply {
            photos().insert(PhotoEntity(ID, "items", ID, "$ID.jpg", "image/jpeg", 0, false, Instant.EPOCH))
            close()
        }
        val header = context.getDatabasePath(NAME).inputStream().use { it.readNBytes(PLAIN_HEADER.length) }
        assertFalse(String(header, Charsets.US_ASCII) == PLAIN_HEADER)

        open().apply {
            assertEquals(1, photos().all().size)
            close()
        }
    }

    private companion object {
        const val NAME = "common-encrypted-test.db"
        const val PLAIN_HEADER = "SQLite format 3"
        const val ID = "00000000-0000-4000-8000-000000000001"
    }
}
