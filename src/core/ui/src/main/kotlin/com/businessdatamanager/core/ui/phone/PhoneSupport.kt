package com.businessdatamanager.core.ui.phone

import androidx.compose.runtime.Immutable
import com.businessdatamanager.core.model.field.PhoneRegion

/**
 * What every phone input control needs besides its value: the country list, the recent block (most recent first)
 * and the "Diacritic-insensitive search" setting for searching the list.
 */
@Immutable
data class PhoneSupport(
    val regions: List<PhoneRegion> = emptyList(),
    val recentRegions: List<String> = emptyList(),
    val foldDiacritics: Boolean = true
)
