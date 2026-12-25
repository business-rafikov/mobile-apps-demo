package com.businessdatamanager.feature.contacts.group

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.CommonLimits
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.model.text.normalizedName
import com.businessdatamanager.feature.contacts.GroupStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The group form.
 *
 * @property members the group's member contacts, shown read only; memberships are changed in the contact form
 * @property deletion the open delete confirmation with the number of members
 */
internal data class GroupFormState(
    val name: String = "",
    val type: GroupType = GroupType.OTHERS,
    val members: Int = 0,
    val loading: Boolean = false,
    val missing: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val nameTouched: Boolean = false,
    val saveAttempted: Boolean = false,
    val deletion: Int? = null,
    val deleting: Boolean = false
) {
    val nameInvalid: Boolean get() = name.isBlank() || normalizedName(name).length > CommonLimits.NAME
    val showNameError: Boolean get() = nameTouched || saveAttempted
}

internal enum class GroupFormEvent { CLOSE, SAVE_FAILED, STORAGE_FULL, DELETE_FAILED }

/**
 * Creating, changing and deleting a contact group (`claude/features/contacts.md`, *Groups*): a name and one of the
 * fixed types; a new group starts with Others. No draft, like the category form.
 */
@HiltViewModel
internal class GroupFormViewModel @Inject constructor(
    private val store: GroupStore,
    private val diagnostics: Diagnostics,
    private val saved: SavedStateHandle
) : ViewModel() {
    val groupId: String? = saved.get<String>(ARG_GROUP_ID)

    private val mutableState = MutableStateFlow(restore(saved, groupId))
    val state: StateFlow<GroupFormState> = mutableState.asStateFlow()

    private val mutableSavedName = MutableStateFlow<String?>(null)
    val savedName: StateFlow<String?> = mutableSavedName.asStateFlow()

    private val eventChannel = Channel<GroupFormEvent>(Channel.BUFFERED)
    val events: Flow<GroupFormEvent> = eventChannel.receiveAsFlow()

    init {
        groupId?.let { id -> viewModelScope.launch { open(id) } }
    }

    fun onNameChange(name: String) = change { it.copy(name = name, dirty = true) }

    fun onNameBlur() = change { it.copy(nameTouched = true) }

    fun onTypeChange(type: GroupType) = change { it.copy(type = type, dirty = true) }

    fun save() {
        val current = mutableState.value
        if (current.saving || current.loading || current.missing) return
        if (current.nameInvalid) {
            change { it.copy(saveAttempted = true) }
            return
        }
        change { it.copy(saving = true) }
        viewModelScope.launch {
            val error = diagnostics.attempt(ERROR_SAVE, CONTEXT) {
                store.saveGroup(groupId, normalizedName(current.name), current.type)
            }
            change { it.copy(saving = false, dirty = error != null) }
            eventChannel.send(
                when {
                    error == null -> GroupFormEvent.CLOSE
                    error.isStorageFull() -> GroupFormEvent.STORAGE_FULL
                    else -> GroupFormEvent.SAVE_FAILED
                }
            )
        }
    }

    fun requestDelete() {
        if (groupId == null || mutableState.value.deletion != null) return
        change { it.copy(deletion = it.members) }
    }

    fun cancelDelete() = change { if (it.deleting) it else it.copy(deletion = null) }

    fun confirmDelete() {
        val id = groupId ?: return
        val current = mutableState.value
        if (current.deletion == null || current.deleting) return
        change { it.copy(deleting = true) }
        viewModelScope.launch {
            val ok = diagnostics.attempt(ERROR_DELETE, CONTEXT) { store.deleteGroup(id) } == null
            change { it.copy(deletion = null, deleting = false) }
            eventChannel.send(if (ok) GroupFormEvent.CLOSE else GroupFormEvent.DELETE_FAILED)
        }
    }

    private suspend fun open(id: String) {
        val group = runCatching { store.group(id) }.getOrNull()
        val members = runCatching { store.memberCount(id) }.getOrDefault(0)
        mutableSavedName.value = group?.name
        change { state ->
            when {
                group == null -> state.copy(loading = false, missing = true)
                !state.loading -> state.copy(members = members)
                else -> GroupFormState(name = group.name, type = group.type, members = members)
            }
        }
    }

    private fun change(transform: (GroupFormState) -> GroupFormState) {
        mutableState.update(transform)
        val state = mutableState.value
        if (state.loading || state.missing) return
        saved[KEY_NAME] = state.name
        saved[KEY_TYPE] = state.type.key
        saved[KEY_DIRTY] = state.dirty
        saved[KEY_TOUCHED] = state.nameTouched
    }

    companion object {
        /** Navigation argument (`GroupFormRoute`). */
        const val ARG_GROUP_ID = "groupId"

        const val KEY_NAME = "group.name"
        const val KEY_TYPE = "group.type"
        const val KEY_DIRTY = "group.dirty"
        const val KEY_TOUCHED = "group.touched"
        private const val ERROR_SAVE = "groups.save_failed"
        private const val ERROR_DELETE = "groups.delete_failed"
        private const val CONTEXT = "groups.form"
    }
}

private fun restore(saved: SavedStateHandle, groupId: String?): GroupFormState {
    val name = saved.get<String>(GroupFormViewModel.KEY_NAME) ?: return GroupFormState(loading = groupId != null)
    return GroupFormState(
        name = name,
        type = GroupType.fromKey(saved.get<String>(GroupFormViewModel.KEY_TYPE).orEmpty()),
        dirty = saved.get<Boolean>(GroupFormViewModel.KEY_DIRTY) ?: false,
        nameTouched = saved.get<Boolean>(GroupFormViewModel.KEY_TOUCHED) ?: false
    )
}
