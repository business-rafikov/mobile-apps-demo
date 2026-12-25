package com.businessdatamanager.core.settings

import com.businessdatamanager.core.model.domain.DomainSetting
import com.businessdatamanager.core.model.domain.DomainSettingValues
import kotlinx.coroutines.flow.Flow

/** The values of the settings that the active domain declares (claude/features/settings.md, *Domain settings*). */
interface DomainSettingsRepository {
    val domainSettings: Flow<DomainSettingValues>

    suspend fun set(setting: DomainSetting.Toggle, value: Boolean)

    /** @param key one of the setting's options */
    suspend fun set(setting: DomainSetting.Choice, key: String)
}
