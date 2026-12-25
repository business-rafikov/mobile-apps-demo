package com.businessdatamanager.feature.settings

/** One entry of the Settings page; the page's filter searches its [name]. */
internal sealed interface SettingEntry {
    val name: String

    /**
     * On or off, changed in place.
     *
     * @property hint shown below the name, such as why the entry is not [enabled]
     */
    class Toggle(
        override val name: String,
        val checked: Boolean,
        val enabled: Boolean = true,
        val hint: String? = null,
        val onChange: (Boolean) -> Unit
    ) : SettingEntry

    /** Does something at a tap. */
    class Action(override val name: String, val onClick: () -> Unit) : SettingEntry

    /** Shows its [value]; a tap opens [editor]. */
    class Value(override val name: String, val value: String, val editor: SettingEditor) : SettingEntry

    /** Only informs. */
    class Info(override val name: String, val value: String?) : SettingEntry
}

/**
 * @property title the heading of the entries
 * @property explanation shown between the heading and the entries
 * @property isSecurity shows the warning about encryption laws above the entries
 * @property isData the entries about stored data
 */
internal class SettingGroup(
    val title: String,
    val entries: List<SettingEntry>,
    val explanation: String? = null,
    val isSecurity: Boolean = false,
    val isData: Boolean = false
) {
    fun with(entries: List<SettingEntry>) = SettingGroup(title, entries, explanation, isSecurity, isData)
}

/** How the value of a setting is changed. */
internal sealed interface SettingEditor {
    /** A few options; a tap on one stores it. */
    class Options(val options: List<Option>) : SettingEditor

    /** @property onSave gets the trimmed text; `null` = empty */
    class TextInput(val text: String, val isEmail: Boolean, val onSave: (String?) -> Unit) : SettingEditor

    /** @property defaultLabel the entry for no language of its own, stored as `null` */
    class Language(val selected: String?, val defaultLabel: String, val onSelect: (String?) -> Unit) : SettingEditor

    /** @property special entries above the countries, as key to label */
    class Region(val selected: String, val special: List<Pair<String, String>>, val onSelect: (String) -> Unit) :
        SettingEditor

    /** @property customDays the stored number of days that is none of the [options]; `null` = one of them is chosen */
    class KeepRecords(val options: List<Option>, val customDays: Int?, val onCustomDays: (Int) -> Unit) : SettingEditor

    class CurrencyChoice(val selected: String?, val onSelect: (String) -> Unit) : SettingEditor
}

internal class Option(val label: String, val selected: Boolean, val onSelect: () -> Unit)
