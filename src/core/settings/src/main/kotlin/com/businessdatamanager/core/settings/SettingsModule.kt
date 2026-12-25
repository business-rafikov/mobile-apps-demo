package com.businessdatamanager.core.settings

import android.content.Context
import android.content.res.Resources
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.businessdatamanager.core.crypto.EncryptionConsent
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

@Module
@InstallIn(SingletonComponent::class)
internal interface SettingsModule {
    @Binds
    fun bindSettingsRepository(repository: DataStoreSettingsRepository): SettingsRepository

    @Binds
    fun bindExportSettings(repository: DataStoreExportSettings): ExportSettingsRepository

    @Binds
    fun bindSecuritySettings(repository: DataStoreSecuritySettings): SecuritySettingsRepository

    @Binds
    fun bindDataSettings(repository: DataStoreDataSettings): DataSettingsRepository

    @Binds
    fun bindDomainSettings(repository: DataStoreDomainSettings): DomainSettingsRepository

    @Binds
    fun bindStorageHistory(repository: DataStoreStorageHistory): StorageHistoryRepository

    companion object {
        @Provides
        @Singleton
        fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                corruptionHandler = damagedSettings,
                scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                produceFile = { context.preferencesDataStoreFile(SETTINGS_FILE) }
            )

        /** The system locale list, not the app language (claude/features/settings.md, *Currency*). */
        @Provides
        fun provideSystemCurrency(): SystemCurrency = SystemCurrency {
            val locales = Resources.getSystem().configuration.locales
            SystemCurrency.firstOf((0 until locales.size()).map { locales[it] })
        }

        /** "Allow encryption" guards key creation in `:core:crypto` (claude/features/storage-encryption.md). */
        @Provides
        fun provideEncryptionConsent(settings: SettingsRepository): EncryptionConsent =
            EncryptionConsent { settings.isEncryptionAllowed.first() }

        private const val SETTINGS_FILE = "settings"
    }
}
