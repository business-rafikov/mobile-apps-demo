package com.businessdatamanager.feature.locations.list

import android.icu.text.Collator
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.locations.LocationExport
import com.businessdatamanager.feature.locations.LocationStore
import com.businessdatamanager.feature.locations.navigation.LocationTitles
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * @property rows the locations after the filter; `null` while they load
 * @property total how many locations exist
 */
internal data class LocationListState(val rows: List<Location>? = null, val total: Int = 0)

/** The Locations section's list (`claude/features/locations.md`, *Location list*). */
@HiltViewModel
internal class LocationListViewModel(
    store: LocationStore,
    settings: SettingsRepository,
    private val export: LocationExport,
    private val saved: SavedStateHandle,
    background: CoroutineDispatcher
) : ViewModel() {
    @Inject
    constructor(
        store: LocationStore,
        settings: SettingsRepository,
        export: LocationExport,
        saved: SavedStateHandle
    ) : this(store, settings, export, saved, Dispatchers.Default)

    private val mutableFilter = MutableStateFlow(saved.get<String>(KEY_FILTER).orEmpty())
    val filter: StateFlow<String> = mutableFilter.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())

    /** Apart from the filter, so typing does not sort again. */
    private val sorted = combine(store.locations(), locale) { locations, locale ->
        locations.sortedWith(compareBy(Collator.getInstance(locale)::compare) { it.name })
    }

    val state: StateFlow<LocationListState> = combine(
        sorted,
        mutableFilter,
        settings.diacriticInsensitiveSearch,
        locale
    ) { locations, filter, fold, locale ->
        val search = TextSearch(locale, fold)
        val rows = locations.filter { filter.isBlank() || search.matches(it.name, filter) }
        LocationListState(rows, locations.size)
    }.flowOn(background).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LocationListState())

    /** Hands the locations the list shows to the export screen. */
    fun export(titles: LocationTitles) = export.prepare(titles, state.value.rows.orEmpty())

    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onFilterChange(text: String) {
        mutableFilter.value = text
        saved[KEY_FILTER] = text
    }

    private companion object {
        const val KEY_FILTER = "locations.filter"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
