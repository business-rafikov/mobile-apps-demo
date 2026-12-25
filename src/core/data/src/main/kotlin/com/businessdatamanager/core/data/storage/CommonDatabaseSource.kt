package com.businessdatamanager.core.data.storage

import androidx.room.RoomDatabase
import com.businessdatamanager.core.data.db.CommonDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Hands out the one open `common.db`, opening it on first use. */
internal interface CommonDatabaseSource {
    suspend fun database(): CommonDatabase

    /** Closes it, e.g., before its files are deleted; the next [database] call reopens it. */
    suspend fun close()
}

/** @param onCreate runs when the file is created, e.g., to add the default groups */
internal class OpenedCommonDatabase(
    private val opener: DatabaseOpener,
    private val onCreate: RoomDatabase.Callback? = null
) : CommonDatabaseSource {
    private val mutex = Mutex()
    private var database: CommonDatabase? = null

    override suspend fun database(): CommonDatabase = mutex.withLock {
        database ?: opener.open(
            CommonDatabase::class.java,
            DatabaseOpener.COMMON_DB,
            CommonDatabase.MIGRATIONS,
            onCreate
        ).also { database = it }
    }

    override suspend fun close() = mutex.withLock {
        database?.close()
        database = null
    }
}
