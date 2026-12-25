package com.businessdatamanager.core.crypto

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.businessdatamanager.core.diagnostics.Diagnostics
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Keys and the password vault. [EncryptionConsent] is bound by the settings layer (build sequence, step 11); until
 * then nothing injects [KeyManager].
 */
@Module
@InstallIn(SingletonComponent::class)
internal object CryptoModule {
    @Provides
    @Singleton
    fun provideKeyManager(
        @ApplicationContext context: Context,
        consent: EncryptionConsent,
        diagnostics: Diagnostics
    ): KeyManager = KeyManager(
        masterKey = KeystoreMasterKey(),
        // noBackupFilesDir: keys never leave the device (claude/features/storage-encryption.md).
        files = KeyFiles(context.noBackupFilesDir.resolve(KEY_DIRECTORY)),
        consent = consent,
        diagnostics = diagnostics,
        ioDispatcher = Dispatchers.IO
    )

    @Provides
    @Singleton
    fun providePasswordVault(
        @ApplicationContext context: Context,
        keys: KeyManager,
        diagnostics: Diagnostics
    ): PasswordVault = PasswordVault(vaultDataStore(context, diagnostics), keys, diagnostics)

    /** Not a binding: the settings module already binds an unqualified `DataStore<Preferences>`. */
    private fun vaultDataStore(context: Context, diagnostics: Diagnostics): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = damagedVault(diagnostics),
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile(PasswordVault.FILE) }
        )

    /** A damaged file never becomes readable again: an empty one replaces it, and the password is asked for again. */
    fun damagedVault(diagnostics: Diagnostics) = ReplaceFileCorruptionHandler { error ->
        diagnostics.report(error, PasswordVault.ERROR_UNREADABLE, PasswordVault.CONTEXT_LOAD)
        emptyPreferences()
    }

    private const val KEY_DIRECTORY = "crypto"
}
