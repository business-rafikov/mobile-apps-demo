package com.businessdatamanager.feature.contacts.contact

import android.icu.text.Collator
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.phone.phoneDefaultRegion
import com.businessdatamanager.core.ui.search.ContactSearch
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.contacts.ContactExport
import com.businessdatamanager.feature.contacts.ContactsStore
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

/** A contact of the list with the names of its groups, sorted. */
internal data class ContactRow(val contact: Contact, val groupNames: List<String>)

/**
 * @property rows the contacts after the filter; `null` while they load
 * @property total how many contacts exist, so an empty list can tell "none yet" from "no match"
 */
internal data class ContactListState(val rows: List<ContactRow>? = null, val total: Int = 0)

/**
 * The Contacts section's list (`claude/features/contacts.md`): contacts sorted by name with the formatting locale's
 * collator, each with its phone number and groups, narrowed by a filter on the name and the phone number.
 */
@HiltViewModel
internal class ContactListViewModel(
    store: ContactsStore,
    settings: SettingsRepository,
    val phones: PhoneNumbers,
    private val export: ContactExport,
    private val saved: SavedStateHandle,
    background: CoroutineDispatcher
) : ViewModel() {
    @Inject
    constructor(
        store: ContactsStore,
        settings: SettingsRepository,
        phones: PhoneNumbers,
        export: ContactExport,
        saved: SavedStateHandle
    ) : this(store, settings, phones, export, saved, Dispatchers.Default)

    private val mutableFilter = MutableStateFlow(saved.get<String>(KEY_FILTER).orEmpty())
    val filter: StateFlow<String> = mutableFilter.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())

    private val search = combine(settings.diacriticInsensitiveSearch, locale) { fold, locale ->
        ContactSearch(TextSearch(locale, fold), phones, phoneDefaultRegion(null, locale))
    }

    /** Apart from the filter, so typing does not sort again. */
    private val sorted = combine(
        store.contacts(),
        store.groups(),
        store.memberships(),
        locale
    ) { contacts, groups, memberships, locale ->
        val collator = Collator.getInstance(locale)
        val groupNames = groups.associate { it.id to it.name }
        contacts.sortedWith(compareBy(collator::compare) { it.name }).map { contact ->
            val names = memberships[contact.id].orEmpty().mapNotNull(groupNames::get)
            ContactRow(contact, names.sortedWith(collator::compare))
        }
    }

    val state: StateFlow<ContactListState> = combine(sorted, mutableFilter, search) { rows, filter, search ->
        val shown = if (filter.isBlank()) {
            rows
        } else {
            rows.filter {
                search.matches(it.contact.name, it.contact.phone, filter)
            }
        }
        ContactListState(shown, rows.size)
    }.flowOn(background).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ContactListState())

    /** Hands the contacts the list shows to the export screen. */
    fun export(title: Int, groupsTitle: Int) = export.contacts(title, groupsTitle, state.value.rows.orEmpty())

    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onFilterChange(text: String) {
        mutableFilter.value = text
        saved[KEY_FILTER] = text
    }

    companion object {
        const val KEY_FILTER = "contacts.filter"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
