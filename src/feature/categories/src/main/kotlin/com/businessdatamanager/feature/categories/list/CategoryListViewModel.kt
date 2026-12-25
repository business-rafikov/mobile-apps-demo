package com.businessdatamanager.feature.categories.list

import android.icu.text.Collator
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.CategoryNode
import com.businessdatamanager.core.data.asTree
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.categories.CategoryExport
import com.businessdatamanager.feature.categories.CategoryStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What the Categories list shows.
 *
 * @property rows the categories in tree order after the name filter; `null` while they load
 * @property total how many categories exist, so an empty list can tell "none yet" from "no match"
 */
internal data class CategoryListState(val rows: List<CategoryNode>? = null, val total: Int = 0)

/**
 * The Categories section's list (`claude/features/categories.md`): the two-level tree sorted with the formatting
 * locale's collator, narrowed by a name filter that keeps the context of each match (its parent, or its matching
 * sub-categories). Categories are a small user-made tree, so the list reads them whole.
 */
@HiltViewModel
internal class CategoryListViewModel @Inject constructor(
    store: CategoryStore,
    settings: SettingsRepository,
    private val export: CategoryExport,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val mutableFilter = MutableStateFlow(saved.get<String>(KEY_FILTER).orEmpty())
    val filter: StateFlow<String> = mutableFilter.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())

    val state: StateFlow<CategoryListState> = combine(
        store.observeAll(),
        mutableFilter,
        settings.diacriticInsensitiveSearch,
        locale
    ) { categories, filter, fold, locale ->
        val tree = categories.asTree(Collator.getInstance(locale)::compare)
        CategoryListState(rows = narrowed(tree, filter, TextSearch(locale, fold)), total = categories.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CategoryListState())

    /** Hands the categories the list shows to the export screen. */
    fun export(title: Int) = export.prepare(title, state.value.rows.orEmpty())

    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onFilterChange(text: String) {
        mutableFilter.value = text
        saved[KEY_FILTER] = text
    }

    companion object {
        const val KEY_FILTER = "categories.filter"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** The nodes matching [filter], with the parent of a matching sub-category and the matching children of a parent. */
private fun narrowed(tree: List<CategoryNode>, filter: String, search: TextSearch): List<CategoryNode> {
    if (filter.isBlank()) return tree
    val matching = tree.filter { search.matches(it.category.name, filter) }.map { it.category.id }.toSet()
    val parentsOfMatches = tree.filter { it.category.id in matching }.mapNotNull { it.parent?.id }.toSet()
    return tree.filter { node ->
        val id = node.category.id
        id in matching || id in parentsOfMatches || node.parent?.id in matching
    }
}
