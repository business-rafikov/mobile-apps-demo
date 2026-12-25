package com.businessdatamanager.feature.contacts.group

import android.icu.text.Collator
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Group
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.contacts.ContactExport
import com.businessdatamanager.feature.contacts.GroupStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** A group of the list with its number of member contacts. */
internal data class GroupRow(val group: Group, val members: Int)

/** @property rows the groups after the filter; `null` while they load */
internal data class GroupListState(val rows: List<GroupRow>? = null, val total: Int = 0)

/**
 * The Groups section's list (`claude/features/contacts.md`, *Groups*): the groups sorted by name with the formatting
 * locale's collator, each with its type and number of members, narrowed by a name filter.
 */
@HiltViewModel
internal class GroupListViewModel @Inject constructor(
    store: GroupStore,
    settings: SettingsRepository,
    private val export: ContactExport,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val mutableFilter = MutableStateFlow(saved.get<String>(KEY_FILTER).orEmpty())
    val filter: StateFlow<String> = mutableFilter.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())

    val state: StateFlow<GroupListState> = combine(
        store.groups(),
        store.memberships(),
        mutableFilter,
        settings.diacriticInsensitiveSearch,
        locale
    ) { groups, memberships, filter, fold, locale ->
        val counts = memberships.values.flatten().groupingBy { it }.eachCount()
        val search = TextSearch(locale, fold)
        val rows = groups.sortedWith(compareBy(Collator.getInstance(locale)::compare) { it.name })
            .filter { filter.isBlank() || search.matches(it.name, filter) }
            .map { GroupRow(it, counts[it.id] ?: 0) }
        GroupListState(rows, groups.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GroupListState())

    /** Hands the groups the list shows to the export screen. */
    fun export(title: Int, contactsTitle: Int) =
        export.groups(title, contactsTitle, state.value.rows.orEmpty().map { it.group })

    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onFilterChange(text: String) {
        mutableFilter.value = text
        saved[KEY_FILTER] = text
    }

    companion object {
        const val KEY_FILTER = "groups.filter"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
