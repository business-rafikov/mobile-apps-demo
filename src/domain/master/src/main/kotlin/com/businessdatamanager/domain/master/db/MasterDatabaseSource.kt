package com.businessdatamanager.domain.master.db

import com.businessdatamanager.core.data.storage.DatabaseOpener
import com.businessdatamanager.core.data.storage.DomainDatabaseHandle
import com.businessdatamanager.core.data.storage.compact
import com.businessdatamanager.core.data.storage.isIntact
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Hands out the one open `domain.db`, opening it on first use. */
internal interface MasterDatabaseSource : DomainDatabaseHandle {
    suspend fun database(): MasterDatabase
}

/** Plain or SQLCipher, like `common.db` ([DatabaseOpener], `claude/features/storage-encryption.md`). */
@Singleton
internal class OpenedMasterDatabase @Inject constructor(private val opener: DatabaseOpener) : MasterDatabaseSource {
    private val mutex = Mutex()
    private var database: MasterDatabase? = null

    override suspend fun database(): MasterDatabase = mutex.withLock {
        database ?: opener.open(MasterDatabase::class.java, DatabaseOpener.DOMAIN_DB, MasterDatabase.MIGRATIONS)
            .also { database = it }
    }

    override suspend fun isIntact(thorough: Boolean) = database().isIntact(thorough)

    override suspend fun compact() = database().compact()

    override suspend fun close() = mutex.withLock {
        database?.close()
        database = null
    }
}
