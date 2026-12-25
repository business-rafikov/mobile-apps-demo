package com.businessdatamanager.core.data.storage

import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import androidx.room.RoomDatabase
import com.businessdatamanager.core.diagnostics.Diagnostics
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SQLiteNotADatabaseException

/** What [StoredDataCheck] found. */
enum class StoredDataState {
    INTACT,

    /** The databases open, but some of the records in them cannot be read. */
    PARTLY_DAMAGED,

    /** A database cannot be opened at all. */
    UNREADABLE
}

/** One database that [StoredDataCheck] looks at. */
internal interface CheckedDatabase {
    /** Without the file there is nothing to check, and checking must not create it. */
    val file: File

    /** @see isIntact */
    suspend fun isIntact(thorough: Boolean): Boolean

    suspend fun close()
}

/**
 * Finds a damaged `common.db` or `domain.db` at the app start (`claude/main/robustness.md`, *Damaged databases*).
 * Opening them is quick and finds a file that is no database any more. Reading all of a large one is not, so that is
 * done only after the app met damaged content, which [mark] remembers.
 */
class StoredDataCheck internal constructor(
    private val databases: List<CheckedDatabase>,
    private val mark: DamageMark,
    private val diagnostics: Diagnostics
) {
    /** The app met damaged content, and no check has found the databases intact since. */
    val isSuspected: Boolean get() = mark.isSet

    /** Closes the databases when they are not intact, so that their files can be deleted. */
    suspend fun run(): StoredDataState = withContext(Dispatchers.IO) {
        val states = databases.filter { it.file.exists() }.map { check(it) }
        val state = states.filterNotNull().maxOrNull() ?: StoredDataState.INTACT
        when {
            state != StoredDataState.INTACT -> databases.forEach { it.close() }
            null !in states -> mark.clear()
        }
        state
    }

    /** `null` = it cannot be checked now, for another reason than damage. */
    private suspend fun check(database: CheckedDatabase): StoredDataState? = try {
        when {
            !database.isIntact(thorough = false) -> StoredDataState.UNREADABLE
            isSuspected && !isWhollyIntact(database) -> StoredDataState.PARTLY_DAMAGED
            else -> StoredDataState.INTACT
        }
    } catch (e: SQLiteException) {
        if (!e.isDamage()) {
            // Such as a full storage, which the app reports where it matters.
            null
        } else {
            diagnostics.report(e, ERROR_DAMAGED, CONTEXT)
            StoredDataState.UNREADABLE
        }
    } catch (_: StorageLockedException) {
        // The recovery screen is for that.
        null
    }

    private suspend fun isWhollyIntact(database: CheckedDatabase): Boolean = try {
        database.isIntact(thorough = true).also { if (!it) diagnostics.event(ERROR_DAMAGED) }
    } catch (e: SQLiteException) {
        if (!e.isDamage()) throw e
        diagnostics.report(e, ERROR_DAMAGED, CONTEXT)
        false
    }

    /** Remembers damaged content that ends the app, before the handler installed earlier runs. */
    fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (error.isDamage()) mark.set()
            previous?.uncaughtException(thread, error)
        }
    }

    private companion object {
        const val ERROR_DAMAGED = "data.database.damaged"
        const val CONTEXT = "data.check"
    }
}

/** An empty file: it is there while the databases may be damaged. */
internal class DamageMark(private val file: File) {
    val isSet: Boolean get() = file.exists()

    fun set() {
        try {
            file.parentFile?.mkdirs()
            file.createNewFile()
        } catch (_: IOException) {
            // The next damaged content tries again.
        }
    }

    fun clear() {
        file.delete()
    }
}

/**
 * Opens the database.
 *
 * @param thorough also reads all of it
 * @throws SQLiteException when it cannot be opened or read
 */
suspend fun RoomDatabase.isIntact(thorough: Boolean): Boolean = withContext(Dispatchers.IO) {
    val query = if (thorough) "PRAGMA quick_check(1)" else "PRAGMA user_version"
    openHelper.writableDatabase.query(query).use { it.moveToFirst() && (!thorough || it.getString(0) == "ok") }
}

private fun Throwable.isDamage(): Boolean = generateSequence(this) { it.cause }.take(MAX_CAUSES)
    .any { it is SQLiteDatabaseCorruptException || it is SQLiteNotADatabaseException }

/** A chain of causes may be a circle. */
private const val MAX_CAUSES = 10
