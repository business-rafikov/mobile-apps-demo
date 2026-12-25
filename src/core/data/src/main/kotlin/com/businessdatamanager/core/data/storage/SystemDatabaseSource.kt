package com.businessdatamanager.core.data.storage

import android.content.Context
import androidx.room.Room
import com.businessdatamanager.core.data.db.SystemDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Hands out the one open `system.db`. */
internal interface SystemDatabaseSource {
    suspend fun database(): SystemDatabase
}

/** Opens `system.db` as plain SQLite, whatever the storage encryption (`claude/data/system-db.md`). */
internal class OpenedSystemDatabase(private val context: Context) : SystemDatabaseSource {
    private val mutex = Mutex()
    private var database: SystemDatabase? = null

    override suspend fun database(): SystemDatabase = mutex.withLock {
        database ?: Room.databaseBuilder(context, SystemDatabase::class.java, DatabaseOpener.SYSTEM_DB)
            .addMigrations(*SystemDatabase.MIGRATIONS)
            .build()
            .also { database = it }
    }
}
