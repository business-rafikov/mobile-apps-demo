package com.businessdatamanager.core.ui.language

import androidx.annotation.StringRes
import com.businessdatamanager.core.l10n.R

/**
 * The groups of the language list (claude/main/localization.md §3, *Language list*). Which languages a group holds is
 * data of the language catalog ([LanguageCatalog]); [id] is the group's key there.
 */
enum class LanguageGroup(val id: String, @StringRes val label: Int) {
    AFRICA_EUROPEAN("africa_european", R.string.languages_group_africa_european),
    AFRICA_INDIGENOUS("africa_indigenous", R.string.languages_group_africa_indigenous),
    CENTRAL_ASIA("central_asia", R.string.languages_group_central_asia),
    EAST_ASIA("east_asia", R.string.languages_group_east_asia),
    EUROPE("europe", R.string.languages_group_europe),
    SOUTH_ASIA("south_asia", R.string.languages_group_south_asia),
    LATIN_AMERICA("latin_america", R.string.languages_group_latin_america),
    MIDDLE_EAST("middle_east", R.string.languages_group_middle_east),
    SOUTHEAST_ASIA("southeast_asia", R.string.languages_group_southeast_asia)
}
