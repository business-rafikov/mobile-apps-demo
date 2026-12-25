package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class DataStoreSecuritySettings @Inject constructor(private val dataStore: DataStore<Preferences>) :
    SecuritySettingsRepository {

    override val securitySettings: Flow<SecuritySettings> = dataStore.preferencesOrNull()
        .map { it?.let(::read) ?: SecuritySettings(isReadable = false) }
        .distinctUntilChanged()

    override suspend fun setEncryptBackups(enabled: Boolean) {
        dataStore.edit { prefs ->
            check(!enabled || prefs[SettingsKeys.ALLOW_ENCRYPTION] == true) { "Encryption is not allowed" }
            prefs[Keys.ENCRYPT_BACKUPS] = enabled
        }
    }

    override suspend fun setAppLock(enabled: Boolean) {
        dataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    override suspend fun setAutoLock(value: AutoLock) {
        dataStore.edit { it[Keys.AUTO_LOCK] = value.name }
    }

    override suspend fun disallowEncryption() {
        dataStore.edit { prefs -> SettingsKeys.ENCRYPTION.forEach { prefs.remove(it) } }
    }

    override suspend fun confirmReset() {
        dataStore.edit { it.remove(SettingsKeys.WAS_RESET) }
    }

    private fun read(prefs: Preferences): SecuritySettings {
        val allowed = prefs[SettingsKeys.ALLOW_ENCRYPTION] == true
        return SecuritySettings(
            allowEncryption = allowed,
            encryptStoredData = allowed && prefs[SettingsKeys.ENCRYPT_STORED_DATA] == true,
            encryptBackups = allowed && prefs[Keys.ENCRYPT_BACKUPS] != false,
            appLock = prefs[Keys.APP_LOCK] == true,
            autoLock = AutoLock.entries.firstOrNull { it.name == prefs[Keys.AUTO_LOCK] } ?: AutoLock.ONE_MINUTE,
            wereReset = prefs[SettingsKeys.WAS_RESET] == true
        )
    }

    /** Stored key names and values are persisted: never rename them. */
    private object Keys {
        val ENCRYPT_BACKUPS = SettingsKeys.ENCRYPT_BACKUPS
        val APP_LOCK = SettingsKeys.APP_LOCK
        val AUTO_LOCK = stringPreferencesKey("auto_lock")
    }
}
