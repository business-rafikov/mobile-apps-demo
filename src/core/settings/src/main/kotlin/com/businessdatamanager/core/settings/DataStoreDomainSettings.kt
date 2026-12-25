package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.businessdatamanager.core.model.domain.DomainSetting
import com.businessdatamanager.core.model.domain.DomainSettingValues
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class DataStoreDomainSettings @Inject constructor(private val dataStore: DataStore<Preferences>) :
    DomainSettingsRepository {

    // As in DataStoreSettingsRepository: an unreadable file means the defaults, never a crash.
    override val domainSettings: Flow<DomainSettingValues> = dataStore.preferencesOrNull()
        .map { it ?: emptyPreferences() }
        .map { prefs ->
            DomainSettingValues(
                prefs.asMap().entries.filter { it.key.name.startsWith(PREFIX) }
                    .associate { it.key.name.removePrefix(PREFIX) to it.value.toString() }
            )
        }
        .distinctUntilChanged()

    override suspend fun set(setting: DomainSetting.Toggle, value: Boolean) = store(setting, value.toString())

    override suspend fun set(setting: DomainSetting.Choice, key: String) {
        require(setting.options.any { it.key == key }) { "Not an option of the setting" }
        store(setting, key)
    }

    private suspend fun store(setting: DomainSetting, value: String) {
        dataStore.edit { it[stringPreferencesKey(PREFIX + setting.id)] = value }
    }

    private companion object {
        /** Persisted: never rename it. No common key starts with it. */
        const val PREFIX = "domain_"
    }
}
