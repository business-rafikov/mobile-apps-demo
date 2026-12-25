package com.businessdatamanager.feature.categories.form

import android.icu.text.Collator
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.CategoryDeletionImpact
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.model.text.normalizedName
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.feature.categories.CategoryStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the name cannot be saved. */
internal enum class NameError { REQUIRED, TOO_LONG }

/**
 * The category form.
 *
 * @property parentId the chosen parent (`null` = top level)
 * @property hasChildren the category has sub-categories, so it stays at the top level
 * @property nameTouched the user has left the name field, so its error is shown
 * @property deletion the open delete confirmation with what the delete also affects
 */
internal data class CategoryFormState(
    val name: String = "",
    val parentId: String? = null,
    val hasChildren: Boolean = false,
    val loading: Boolean = false,
    val missing: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val nameTouched: Boolean = false,
    val saveAttempted: Boolean = false,
    val deletion: CategoryDeletionImpact? = null,
    val deleting: Boolean = false
) {
    val nameError: NameError?
        get() = when {
            name.isBlank() -> NameError.REQUIRED
            normalizedName(name).length > MAX_NAME -> NameError.TOO_LONG
            else -> null
        }

    val showNameError: Boolean get() = nameTouched || saveAttempted

    companion object {
        /** `categories.name` (`claude/data/common-db.md`). */
        const val MAX_NAME = 100
    }
}

internal enum class CategoryFormEvent { CLOSE, SAVE_FAILED, STORAGE_FULL, DELETE_FAILED }

/**
 * Creating, changing and deleting a category (`claude/features/categories.md`): a name and a parent among the
 * top-level categories; a category with sub-categories stays at the top level. No draft: the entries survive
 * rotation and process death in [SavedStateHandle], and Back asks before discarding changes.
 */
@HiltViewModel
internal class CategoryFormViewModel @Inject constructor(
    private val store: CategoryStore,
    private val diagnostics: Diagnostics,
    settings: SettingsRepository,
    private val saved: SavedStateHandle
) : ViewModel() {
    /** The edited category; `null` for a new one. */
    val categoryId: String? = saved.get<String>(ARG_CATEGORY_ID)

    private val mutableState = MutableStateFlow(restore(saved, categoryId))
    val state: StateFlow<CategoryFormState> = mutableState.asStateFlow()

    private val locale = MutableStateFlow(Locale.getDefault())

    /** The "Diacritic-insensitive search" setting, for the search in the parent list. */
    val foldDiacritics: StateFlow<Boolean> =
        settings.diacriticInsensitiveSearch.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** The saved name of the edited category, for the title. */
    private val mutableSavedName = MutableStateFlow<String?>(null)
    val savedName: StateFlow<String?> = mutableSavedName.asStateFlow()

    /** The possible parents: the top-level categories except this one, sorted with the locale's collator. */
    val parents: StateFlow<List<Category>> = combine(store.observeAll(), locale) { all, locale ->
        val collator = Collator.getInstance(locale)
        all.filter { it.parentId == null && it.id != categoryId }.sortedWith(compareBy(collator::compare) { it.name })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val eventChannel = Channel<CategoryFormEvent>(Channel.BUFFERED)
    val events: Flow<CategoryFormEvent> = eventChannel.receiveAsFlow()

    init {
        categoryId?.let { id -> viewModelScope.launch { open(id) } }
    }

    fun setLocale(value: Locale) {
        locale.value = value
    }

    fun onNameChange(name: String) = change { it.copy(name = name, dirty = true) }

    fun onNameBlur() = change { it.copy(nameTouched = true) }

    fun onParentChange(parentId: String?) = change {
        if (it.hasChildren) it else it.copy(parentId = parentId, dirty = true)
    }

    /** Saves a valid form and closes it; otherwise shows the error. A second tap while saving is ignored. */
    fun save() {
        val current = mutableState.value
        if (current.saving || current.loading || current.missing) return
        if (current.nameError != null) {
            change { it.copy(saveAttempted = true) }
            return
        }
        change { it.copy(saving = true) }
        viewModelScope.launch {
            val name = normalizedName(current.name)
            val error = diagnostics.attempt(ERROR_SAVE, CONTEXT) {
                if (categoryId == null) {
                    store.create(name, current.parentId)
                } else {
                    store.update(categoryId, name, current.parentId)
                }
            }
            change { it.copy(saving = false, dirty = error != null) }
            eventChannel.send(
                when {
                    error == null -> CategoryFormEvent.CLOSE
                    error.isStorageFull() -> CategoryFormEvent.STORAGE_FULL
                    else -> CategoryFormEvent.SAVE_FAILED
                }
            )
        }
    }

    /** Opens the delete confirmation with the numbers of sub-categories and linked items. */
    fun requestDelete() {
        val id = categoryId ?: return
        if (mutableState.value.deletion != null) return
        viewModelScope.launch {
            val impact = runCatching { store.deletionImpact(id) }.getOrNull()
            if (impact == null) {
                eventChannel.send(CategoryFormEvent.DELETE_FAILED)
            } else {
                change { it.copy(deletion = impact) }
            }
        }
    }

    fun cancelDelete() = change { if (it.deleting) it else it.copy(deletion = null) }

    fun confirmDelete() {
        val id = categoryId ?: return
        val current = mutableState.value
        if (current.deletion == null || current.deleting) return
        change { it.copy(deleting = true) }
        viewModelScope.launch {
            val ok = diagnostics.attempt(ERROR_DELETE, CONTEXT) { store.delete(id) } == null
            change { it.copy(deletion = null, deleting = false, dirty = it.dirty && !ok) }
            eventChannel.send(if (ok) CategoryFormEvent.CLOSE else CategoryFormEvent.DELETE_FAILED)
        }
    }

    private suspend fun open(id: String) {
        var category: Category? = null
        var hasChildren = false
        val error = diagnostics.attempt(ERROR_LOAD, CONTEXT) {
            category = store.get(id)
            hasChildren = store.observeAll().first().any { it.parentId == id }
        }
        val opened = category.takeIf { error == null }
        mutableSavedName.value = opened?.name
        change { state ->
            when {
                opened == null -> state.copy(loading = false, missing = true)

                // Restored after process death: keep the entries, refresh what the tree allows.
                !state.loading -> state.copy(hasChildren = hasChildren)

                else -> CategoryFormState(name = opened.name, parentId = opened.parentId, hasChildren = hasChildren)
            }
        }
    }

    private fun change(transform: (CategoryFormState) -> CategoryFormState) {
        mutableState.update(transform)
        val state = mutableState.value
        if (state.loading || state.missing) return
        saved[KEY_NAME] = state.name
        saved[KEY_PARENT] = state.parentId
        saved[KEY_DIRTY] = state.dirty
        saved[KEY_TOUCHED] = state.nameTouched
    }

    companion object {
        /** Navigation argument (`CategoryFormRoute`). */
        const val ARG_CATEGORY_ID = "categoryId"

        const val KEY_NAME = "category.name"
        const val KEY_PARENT = "category.parent"
        const val KEY_DIRTY = "category.dirty"
        const val KEY_TOUCHED = "category.touched"
        private const val ERROR_SAVE = "categories.save_failed"
        private const val ERROR_LOAD = "categories.load_failed"
        private const val ERROR_DELETE = "categories.delete_failed"
        private const val CONTEXT = "categories.form"
    }
}

/** The entries kept before process death; an existing category that was not read yet starts loading. */
private fun restore(saved: SavedStateHandle, categoryId: String?): CategoryFormState {
    val name =
        saved.get<String>(CategoryFormViewModel.KEY_NAME) ?: return CategoryFormState(loading = categoryId != null)
    return CategoryFormState(
        name = name,
        parentId = saved.get<String>(CategoryFormViewModel.KEY_PARENT),
        dirty = saved.get<Boolean>(CategoryFormViewModel.KEY_DIRTY) ?: false,
        nameTouched = saved.get<Boolean>(CategoryFormViewModel.KEY_TOUCHED) ?: false
    )
}
