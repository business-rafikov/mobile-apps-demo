package com.businessdatamanager.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.businessdatamanager.core.crypto.KeyManager
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.crypto.PasswordVault
import com.businessdatamanager.core.data.recovery.EncryptedDataRecovery
import com.businessdatamanager.core.data.recovery.RecoveryKeys
import com.businessdatamanager.core.data.recovery.StoredDataWipe
import com.businessdatamanager.core.data.storage.AttachmentFiles
import com.businessdatamanager.core.data.storage.CheckedDatabase
import com.businessdatamanager.core.data.storage.CommonDatabaseSource
import com.businessdatamanager.core.data.storage.DamageMark
import com.businessdatamanager.core.data.storage.DataStoreStorageEncryptionState
import com.businessdatamanager.core.data.storage.DatabaseOpener
import com.businessdatamanager.core.data.storage.DomainDatabaseHandle
import com.businessdatamanager.core.data.storage.EmptyStorageEncryption
import com.businessdatamanager.core.data.storage.MigrationCopies
import com.businessdatamanager.core.data.storage.MigrationFiles
import com.businessdatamanager.core.data.storage.MigrationKeys
import com.businessdatamanager.core.data.storage.OpenedCommonDatabase
import com.businessdatamanager.core.data.storage.OpenedSystemDatabase
import com.businessdatamanager.core.data.storage.SqlCipherCopier
import com.businessdatamanager.core.data.storage.StorageEncryptionMigration
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.data.storage.StoredDataCheck
import com.businessdatamanager.core.data.storage.StoredLogProtection
import com.businessdatamanager.core.data.storage.SystemDatabaseSource
import com.businessdatamanager.core.data.storage.damagedStorageCopy
import com.businessdatamanager.core.data.storage.damagedStorageState
import com.businessdatamanager.core.data.storage.isIntact
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import com.businessdatamanager.core.diagnostics.LogProtectionProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {
    @Provides
    fun provideStorageEncryptionState(store: DataStoreStorageEncryptionState): StorageEncryptionState = store

    @Provides
    @Singleton
    fun provideLogProtection(state: StorageEncryptionState, keys: KeyManager): LogProtectionProvider =
        StoredLogProtection(state, keys)

    @Provides
    @Singleton
    fun provideDatabaseOpener(
        @ApplicationContext context: Context,
        keys: KeyManager,
        state: StorageEncryptionState,
        mark: DamageMark
    ): DatabaseOpener = DatabaseOpener(context, keys, state, onDamaged = mark::set)

    @Provides
    @Singleton
    fun provideCommonDatabase(opener: DatabaseOpener, names: DefaultGroupNames): CommonDatabaseSource =
        OpenedCommonDatabase(opener, DefaultGroups(names))

    @Provides
    @Singleton
    fun provideAttachmentFiles(@ApplicationContext context: Context, keys: KeyManager): AttachmentFiles =
        AttachmentFiles(context.filesDir) { keys.streamingAead() }

    @Provides
    fun provideEmptyStorageEncryption(
        keys: KeyManager,
        state: StorageEncryptionState,
        opener: DatabaseOpener,
        files: AttachmentFiles,
        log: DiagnosticsLog
    ): EmptyStorageEncryption = EmptyStorageEncryption(
        generateKeys = keys::generateKeys,
        state = state,
        databaseFiles = { opener.files(DatabaseOpener.COMMON_DB) + opener.files(DatabaseOpener.DOMAIN_DB) },
        attachmentRoots = files::roots,
        log = log
    )

    @Provides
    @Singleton
    fun provideSystemDatabase(@ApplicationContext context: Context): SystemDatabaseSource =
        OpenedSystemDatabase(context)

    @Provides
    fun provideCommonBackup(
        source: CommonDatabaseSource,
        system: SystemDatabaseSource,
        files: AttachmentFiles,
        state: StorageEncryptionState,
        opener: DatabaseOpener
    ): CommonBackup = StoredDataBackup(source, system, files, state, databaseFiles = {
        opener.files(DatabaseOpener.COMMON_DB) + opener.files(DatabaseOpener.DOMAIN_DB)
    })

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideEncryptedDataRecovery(
        keys: KeyManager,
        vault: PasswordVault,
        state: StorageEncryptionState,
        source: CommonDatabaseSource,
        domainDatabases: Set<@JvmSuppressWildcards DomainDatabaseHandle>,
        photos: PhotoService,
        audio: AudioService,
        files: AttachmentFiles,
        opener: DatabaseOpener,
        diagnostics: Diagnostics,
        log: DiagnosticsLog
    ): EncryptedDataRecovery = EncryptedDataRecovery(
        keys = StoredKeys(keys, vault),
        encryption = state,
        database = source,
        domainDatabases = domainDatabases,
        photos = photos,
        audio = audio,
        files = files,
        databaseFiles = { opener.files(DatabaseOpener.COMMON_DB) + opener.files(DatabaseOpener.DOMAIN_DB) },
        diagnostics = diagnostics,
        log = log
    )
}

/** The storage state, which a damaged file never loses, and the check for damaged databases. */
@Module
@InstallIn(SingletonComponent::class)
internal object StorageSafetyModule {
    private const val DAMAGE_MARK = "databases_damaged"

    @Provides
    @Singleton
    fun provideStorageEncryptionStore(@ApplicationContext context: Context): DataStoreStorageEncryptionState {
        val copy = storageDataStore(damagedStorageCopy) {
            context.preferencesDataStoreFile(DataStoreStorageEncryptionState.COPY_FILE)
        }
        val whenDamaged = damagedStorageState(copy) {
            listOf(DatabaseOpener.COMMON_DB, DatabaseOpener.DOMAIN_DB).map(context::getDatabasePath)
        }
        val store = storageDataStore(whenDamaged) {
            context.preferencesDataStoreFile(DataStoreStorageEncryptionState.FILE)
        }
        return DataStoreStorageEncryptionState(store, copy)
    }

    /** Not a binding: the settings module already binds an unqualified `DataStore<Preferences>`. */
    private fun storageDataStore(
        whenDamaged: ReplaceFileCorruptionHandler<Preferences>,
        file: () -> File
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = whenDamaged,
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        produceFile = file
    )

    @Provides
    @Singleton
    fun provideDamageMark(@ApplicationContext context: Context) =
        DamageMark(context.noBackupFilesDir.resolve(DAMAGE_MARK))

    @Provides
    @Singleton
    fun provideStoredDataCheck(
        @ApplicationContext context: Context,
        source: CommonDatabaseSource,
        domainDatabases: Set<@JvmSuppressWildcards DomainDatabaseHandle>,
        mark: DamageMark,
        diagnostics: Diagnostics
    ): StoredDataCheck {
        val common = object : CheckedDatabase {
            override val file = context.getDatabasePath(DatabaseOpener.COMMON_DB)

            override suspend fun isIntact(thorough: Boolean) = source.database().isIntact(thorough)

            override suspend fun close() = source.close()
        }
        val domain = domainDatabases.map { handle ->
            object : CheckedDatabase {
                override val file = context.getDatabasePath(DatabaseOpener.DOMAIN_DB)

                override suspend fun isIntact(thorough: Boolean) = handle.isIntact(thorough)

                override suspend fun close() = handle.close()
            }
        }
        return StoredDataCheck(domain + common, mark, diagnostics)
    }
}

private class StoredKeys(private val keys: KeyManager, private val vault: PasswordVault) : RecoveryKeys {
    override suspend fun refresh(): KeyState = keys.refresh()

    override suspend fun deleteKeysAndSecrets() {
        vault.forgetExportPassword()
        keys.deleteKeys()
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal object MigrationModule {
    private const val COPIES = "encryption_migration"

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideStoredDataWipe(
        @ApplicationContext context: Context,
        keys: KeyManager,
        vault: PasswordVault,
        store: DataStoreStorageEncryptionState,
        files: AttachmentFiles,
        opener: DatabaseOpener,
        exports: ExportLogStore,
        shares: SharingLogStore
    ) = StoredDataWipe(
        requests = store,
        storage = store,
        files = files,
        keys = StoredKeys(keys, vault),
        databaseFiles = { opener.files(DatabaseOpener.COMMON_DB) + opener.files(DatabaseOpener.DOMAIN_DB) },
        folders = listOf(
            context.filesDir.resolve(COPIES),
            context.getDatabasePath(DatabaseOpener.COMMON_DB).resolveSibling(COPIES)
        ),
        deleteLogs = {
            exports.deleteAll()
            shares.deleteAll()
        }
    )

    @Provides
    @Singleton
    @Suppress("LongParameterList") // Hilt provider: one parameter per collaborator.
    fun provideStorageEncryptionMigration(
        @ApplicationContext context: Context,
        keys: KeyManager,
        vault: PasswordVault,
        store: DataStoreStorageEncryptionState,
        attachments: AttachmentFiles,
        diagnostics: Diagnostics,
        log: DiagnosticsLog
    ): StorageEncryptionMigration {
        val common = context.getDatabasePath(DatabaseOpener.COMMON_DB)
        val files = MigrationFiles(
            databases = listOf(common, context.getDatabasePath(DatabaseOpener.DOMAIN_DB)),
            commonDatabase = common,
            attachments = attachments,
            attachmentCopies = AttachmentFiles(context.filesDir.resolve(COPIES)) { keys.streamingAead() },
            databaseCopies = common.resolveSibling(COPIES),
            freeBytes = { context.filesDir.usableSpace }
        )
        val migrationKeys = object : MigrationKeys {
            override suspend fun generate() = keys.generateKeys()

            override suspend fun dataKey(): ByteArray = keys.dataKey()

            override suspend fun release() {
                if (!vault.hasSavedPassword.first()) keys.deleteKeys()
            }
        }
        return StorageEncryptionMigration(
            copies = MigrationCopies(files, SqlCipherCopier(), migrationKeys),
            keys = migrationKeys,
            state = store,
            store = store,
            diagnostics = diagnostics,
            log = log,
            ioDispatcher = Dispatchers.IO
        )
    }
}

/** The domain registers its `domain.db` handle here (`@IntoSet`); empty until it does. */
@Module
@InstallIn(SingletonComponent::class)
internal interface DomainDatabaseModule {
    @Multibinds
    fun domainDatabases(): Set<DomainDatabaseHandle>
}
