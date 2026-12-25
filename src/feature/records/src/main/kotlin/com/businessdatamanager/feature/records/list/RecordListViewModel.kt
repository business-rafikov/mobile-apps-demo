package com.businessdatamanager.feature.records.list

import android.database.SQLException
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.ItemDeleter
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.RelatedFilter
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.forms.RecordPagingSource
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.FilterDefinition
import com.businessdatamanager.core.model.domain.SortOption
import com.businessdatamanager.core.model.export.RecordSelection as ExportSelection
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.record.FilterValue
import com.businessdatamanager.core.model.record.Record
import com.businessdatamanager.core.model.record.RecordId
import com.businessdatamanager.core.model.record.RecordQuery
import com.businessdatamanager.core.model.record.RecordSearch
import com.businessdatamanager.core.model.record.RecordStore
import com.businessdatamanager.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the user chose above the list: the search text, the sort option (`null` = the domain's first), a value per
 * filter (missing = any value) and the related records of the filter form. A [FilterChoice] is the list's own form of a
 * filter value, so it survives in `SavedStateHandle`.
 */
internal data class ListControls(
    val search: String = "",
    val sortId: String? = null,
    val filters: Map<String, FilterChoice> = emptyMap(),
    val related: RelatedFilter = RelatedFilter()
) {
    val isNarrowed: Boolean get() = search.isNotBlank() || filters.isNotEmpty() || !related.isEmpty
}

internal enum class ListEvent { DELETE_FAILED, EXPORT_FAILED, EXPORT_READY }

/** One value a filter can match: a Yes / No answer, a choice option, or no value. */
internal sealed interface FilterChoice {
    data class Bool(val value: Boolean) : FilterChoice

    data class Option(val key: String) : FilterChoice

    data object NotSet : FilterChoice
}

/**
 * The record list of the Records tab (`claude/features/records.md`): pages of the domain's records in the chosen order,
 * narrowed by the search and the filters, each shown with the domain's list fields. The list reloads whenever the
 * records or the controls change.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
internal class RecordListViewModel @Inject constructor(
    config: DomainConfig,
    private val records: RecordStore,
    related: RelatedRecords,
    val phones: PhoneNumbers,
    settings: SettingsRepository,
    deleter: ItemDeleter,
    private val export: RecordExport,
    private val diagnostics: Diagnostics,
    private val saved: SavedStateHandle
) : ViewModel() {
    /** The fields of a list item, in the domain's order; the first is the item's headline. */
    val listFields: List<FieldDefinition> =
        config.listFields.mapNotNull { id -> config.fields.firstOrNull { it.id == id } }

    val sortOptions: List<SortOption> = config.sortOptions
    val filters: List<Pair<FilterDefinition, FieldDefinition>> =
        config.filters.mapNotNull { filter ->
            config.fields.firstOrNull { it.id == filter.fieldId }?.let { filter to it }
        }
    val hasSearch: Boolean = config.searchFields.isNotEmpty()

    val appCurrency: StateFlow<Currency?> = settings.currency.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val contacts: StateFlow<List<Contact>> = related.contacts().stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    val categories: StateFlow<List<Category>> = related.categories().stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    val locations: StateFlow<List<Location>> = related.locations().stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    val foldDiacritics: StateFlow<Boolean> =
        settings.diacriticInsensitiveSearch.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val mutableControls = MutableStateFlow(restore(saved))
    val controls: StateFlow<ListControls> = mutableControls.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())
    private var current: RecordPagingSource? = null

    private val eventChannel = Channel<ListEvent>(Channel.BUFFERED)
    val events: Flow<ListEvent> = eventChannel.receiveAsFlow()

    val selection = RecordSelection(
        scope = viewModelScope,
        records = records,
        deleter = deleter,
        diagnostics = diagnostics,
        saved = saved,
        onDeleteFailed = { eventChannel.trySend(ListEvent.DELETE_FAILED) }
    )

    /** Typing waits for a short pause; sort and filter changes apply at once. */
    private val query: Flow<RecordQuery> = combine(
        mutableControls.map { it.search }.distinctUntilChanged().debounce { if (it.isEmpty()) 0 else SEARCH_DELAY_MS },
        mutableControls,
        settings.diacriticInsensitiveSearch,
        locale,
        mutableControls.map { it.related }.distinctUntilChanged().flatMapLatest(related::items)
    ) { search, controls, fold, locale, ids ->
        RecordQuery(
            sortId = controls.sortId,
            filters = controls.filters.mapValues { (_, choice) -> choice.toFilterValue() },
            search = search.takeIf { it.isNotBlank() }?.let { RecordSearch(it, fold) },
            ids = ids,
            locale = locale
        )
    }.distinctUntilChanged()

    /** The query the list shows now; Select all takes its items. */
    private var shownQuery: RecordQuery? = null

    val pages: Flow<PagingData<Record>> = query.flatMapLatest { query ->
        shownQuery = query
        Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            RecordPagingSource(records, query).also { current = it }
        }.flow
    }.cachedIn(viewModelScope)

    init {
        // The first emission is the current state, which the first page already shows.
        viewModelScope.launch { records.changes().drop(1).collect { current?.invalidate() } }
        // A deleted contact or category must not keep narrowing the list invisibly.
        viewModelScope.launch {
            related.contacts().collect { list -> keep { it.copy(contacts = it.contacts.existing(list) { c -> c.id }) } }
        }
        viewModelScope.launch {
            related.locations().collect { list ->
                keep { it.copy(locations = it.locations.existing(list) { c -> c.id }) }
            }
        }
        viewModelScope.launch {
            related.categories().collect { list ->
                keep { it.copy(categories = it.categories.existing(list) { c -> c.id }) }
            }
        }
    }

    /** The formatting locale; a title order follows its collator. */
    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onSearchChange(text: String) = change { it.copy(search = text) }

    fun onSortChange(id: String) = change { it.copy(sortId = id) }

    /** [choice] `null` = any value. */
    fun onFilterChange(filterId: String, choice: FilterChoice?) = change { controls ->
        controls.copy(
            filters = if (choice ==
                null
            ) {
                controls.filters - filterId
            } else {
                controls.filters + (filterId to choice)
            }
        )
    }

    fun selectAll() {
        shownQuery?.let(selection::selectAll)
    }

    /** Exports the selected items, or else every item the list shows. */
    fun export(title: Int) {
        val ids = selection.state.value.ids
        val chosen = if (ids.isEmpty()) {
            shownQuery?.let(ExportSelection::Filtered)
        } else {
            ExportSelection.Ids(ids.map(::RecordId).toSet())
        }
        if (chosen == null) return
        viewModelScope.launch {
            val event = try {
                export.prepare(title, chosen)
                ListEvent.EXPORT_READY
            } catch (e: SQLException) {
                diagnostics.report(e, "records.export_failed", "records.export")
                ListEvent.EXPORT_FAILED
            }
            eventChannel.trySend(event)
        }
    }

    fun onRelatedChange(filter: RelatedFilter) = change { it.copy(related = filter) }

    fun clearSearchAndFilters() = change { it.copy(search = "", filters = emptyMap(), related = RelatedFilter()) }

    private fun keep(transform: (RelatedFilter) -> RelatedFilter) {
        val related = mutableControls.value.related
        if (!related.isEmpty && transform(related) != related) change { it.copy(related = transform(it.related)) }
    }

    private fun change(transform: (ListControls) -> ListControls) {
        mutableControls.update(transform)
        val controls = mutableControls.value
        saved[KEY_SEARCH] = controls.search
        saved[KEY_SORT] = controls.sortId
        saved[KEY_FILTERS] = ArrayList(controls.filters.map { (id, choice) -> "$id=${choice.encode()}" })
        saved[KEY_RELATED] = controls.related.toBundle()
    }

    companion object {
        const val PAGE_SIZE = 50

        /** Quiet time after typing before the search runs. */
        const val SEARCH_DELAY_MS = 300L

        const val KEY_SEARCH = "records.search"
        const val KEY_SORT = "records.sort"
        const val KEY_FILTERS = "records.filters"
        const val KEY_RELATED = "records.related"

        private val WHILE_SHOWN = SharingStarted.WhileSubscribed(5_000)
    }
}

private fun FilterChoice.toFilterValue(): FilterValue = when (this) {
    is FilterChoice.Bool -> FilterValue.Equals(FieldValue.Bool(value))
    is FilterChoice.Option -> FilterValue.Equals(FieldValue.Choice(key))
    FilterChoice.NotSet -> FilterValue.NotSet
}

private fun FilterChoice.encode(): String = when (this) {
    is FilterChoice.Bool -> "b:$value"
    is FilterChoice.Option -> "o:$key"
    FilterChoice.NotSet -> "n:"
}

private fun decode(text: String): FilterChoice? {
    val value = text.substringAfter(':', "")
    return when (text.substringBefore(':')) {
        "b" -> value.toBooleanStrictOrNull()?.let(FilterChoice::Bool)
        "o" -> FilterChoice.Option(value)
        "n" -> FilterChoice.NotSet
        else -> null
    }
}

private fun restore(saved: SavedStateHandle) = ListControls(
    search = saved.get<String>(RecordListViewModel.KEY_SEARCH).orEmpty(),
    sortId = saved.get<String>(RecordListViewModel.KEY_SORT),
    filters = saved.get<ArrayList<String>>(RecordListViewModel.KEY_FILTERS).orEmpty().mapNotNull { entry ->
        decode(entry.substringAfter('='))?.let { entry.substringBefore('=') to it }
    }.toMap(),
    related = saved.get<Bundle>(RecordListViewModel.KEY_RELATED)?.toRelatedFilter() ?: RelatedFilter()
)

private fun <T> Set<String>.existing(records: List<T>, id: (T) -> String): Set<String> =
    if (isEmpty()) this else intersect(records.map(id).toSet())
