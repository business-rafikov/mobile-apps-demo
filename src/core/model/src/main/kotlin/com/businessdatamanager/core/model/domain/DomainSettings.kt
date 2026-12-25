package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.text.TextRes

/** The domain's own section of the Settings page (`claude/features/settings.md`, *Domain settings*). */
data class DomainSettings(val title: TextRes, val settings: List<DomainSetting>)

/** A setting of the domain. [id] is a stable key, unique in the domain: the value is stored under it. */
sealed interface DomainSetting {
    val id: String
    val name: TextRes

    data class Toggle(override val id: String, override val name: TextRes, val default: Boolean = false) : DomainSetting

    /** @property default the key of one of the [options] */
    data class Choice(
        override val id: String,
        override val name: TextRes,
        val options: List<ChoiceOption>,
        val default: String
    ) : DomainSetting
}

/** The values of the domain's settings; an unset or unknown stored value is the default. */
data class DomainSettingValues(private val stored: Map<String, String> = emptyMap()) {
    fun isOn(setting: DomainSetting.Toggle): Boolean = stored[setting.id]?.toBooleanStrictOrNull() ?: setting.default

    /** The key of the chosen option. */
    fun chosen(setting: DomainSetting.Choice): String =
        stored[setting.id]?.takeIf { key -> setting.options.any { it.key == key } } ?: setting.default
}
