package com.businessdatamanager.feature.settings

import android.content.Context
import com.businessdatamanager.core.model.domain.DomainSetting
import com.businessdatamanager.core.model.domain.DomainSettingValues
import com.businessdatamanager.core.model.domain.DomainSettings

/** What the entries of the domain's own section change. */
internal class DomainSettingActions(
    val setToggle: (DomainSetting.Toggle, Boolean) -> Unit,
    val setChoice: (DomainSetting.Choice, String) -> Unit
)

/** The domain's own section (`claude/features/settings.md`, *Domain settings*); `null` = the domain has none. */
internal class DomainEntries(
    private val context: Context,
    private val section: DomainSettings?,
    private val values: DomainSettingValues,
    private val actions: DomainSettingActions
) {
    fun group(): SettingGroup? = section?.let { SettingGroup(text(it.title.resId), it.settings.map(::entry)) }

    private fun entry(setting: DomainSetting): SettingEntry = when (setting) {
        is DomainSetting.Toggle -> SettingEntry.Toggle(text(setting.name.resId), values.isOn(setting)) {
            actions.setToggle(setting, it)
        }

        is DomainSetting.Choice -> {
            val chosen = values.chosen(setting)
            SettingEntry.Value(
                text(setting.name.resId),
                text(setting.options.first { it.key == chosen }.label.resId),
                SettingEditor.Options(
                    setting.options.map { option ->
                        Option(text(option.label.resId), option.key == chosen) {
                            actions.setChoice(setting, option.key)
                        }
                    }
                )
            )
        }
    }

    private fun text(id: Int) = context.getString(id)
}
