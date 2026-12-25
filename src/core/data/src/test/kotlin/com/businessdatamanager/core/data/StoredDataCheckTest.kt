package com.businessdatamanager.core.data

import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.room.Room
import com.businessdatamanager.core.data.db.CommonDatabase
import com.businessdatamanager.core.data.storage.CheckedDatabase
import com.businessdatamanager.core.data.storage.DamageMark
import com.businessdatamanager.core.data.storage.KeepingOpenHelperFactory
import com.businessdatamanager.core.data.storage.StoredDataCheck
import com.businessdatamanager.core.data.storage.StoredDataState
import com.businessdatamanager.core.data.storage.isIntact
import com.businessdatamanager.core.diagnostics.Diagnostics
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StoredDataCheckTest {
    private val context = RuntimeEnvironment.getApplication()
    private val database = context.getDatabasePath("common.db")
    private val mark = DamageMark(context.noBackupFilesDir.resolve("mark"))
    private var room = open()
    private val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

    private val check = StoredDataCheck(
        listOf(
            object : CheckedDatabase {
                override val file = database

                override suspend fun isIntact(thorough: Boolean) = room.isIntact(thorough)

                override suspend fun close() = room.close()
            }
        ),
        mark,
        object : Diagnostics {
            override fun report(error: Throwable, code: String, contextTag: String) = Unit

            override fun event(code: String) = Unit
        }
    )

    private fun open() = Room.databaseBuilder(context, CommonDatabase::class.java, "common.db")
        .openHelperFactory(KeepingOpenHelperFactory(mark::set)).build()

    private fun run() = runBlocking { check.run() }

    /** Creates the database, damages the bytes from [start] on and opens it again. */
    private fun damaged(start: Int): ByteArray {
        runBlocking { room.isIntact(thorough = false) }
        room.close()
        val content = database.readBytes().also { it.fill(0x5A, start, start + PAGE) }
        database.writeBytes(content)
        room = open()
        return content
    }

    @After
    fun restore() {
        room.close()
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
    }

    @Test
    fun checkingDoesNotCreateADatabase() {
        assertEquals(StoredDataState.INTACT, run())
        assertFalse(database.exists())
    }

    @Test
    fun aFileThatIsNoDatabaseIsKept() {
        val content = damaged(start = 0)

        assertEquals(StoredDataState.UNREADABLE, run())

        assertArrayEquals(content, database.readBytes())
        assertTrue(check.isSuspected)
    }

    @Test
    fun damagedContentIsSearchedOnlyOnceSuspected() {
        damaged(start = 3 * PAGE)

        assertEquals(StoredDataState.INTACT, run())
        mark.set()
        assertEquals(StoredDataState.PARTLY_DAMAGED, run())
    }

    @Test
    fun aSuspicionEndsWithIntactData() {
        runBlocking { room.isIntact(thorough = false) }
        mark.set()

        assertEquals(StoredDataState.INTACT, run())
        assertFalse(check.isSuspected)
    }

    @Test
    fun onlyACrashOfDamagedContentIsRemembered() {
        var passedOn = 0
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> passedOn++ }
        check.installCrashHandler()
        fun crash(error: Throwable) =
            Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), error)

        crash(IllegalStateException())
        assertFalse(check.isSuspected)
        crash(IllegalStateException(SQLiteDatabaseCorruptException()))
        assertTrue(check.isSuspected)
        assertEquals(2, passedOn)
    }

    private companion object {
        const val PAGE = 4096
    }
}
