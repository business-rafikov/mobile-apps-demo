package com.businessdatamanager.feature.tasks.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.forms.ItemPicker
import com.businessdatamanager.core.forms.RecordFormServices
import com.businessdatamanager.core.forms.RecordFormViewModel
import com.businessdatamanager.feature.tasks.TaskFields
import com.businessdatamanager.feature.tasks.TaskStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The task form (`claude/features/tasks.md`, *Task form*). */
@HiltViewModel
internal class TaskFormViewModel @Inject constructor(
    store: TaskStore,
    services: RecordFormServices,
    val items: ItemPicker,
    saved: SavedStateHandle
) : RecordFormViewModel(TaskFields.form, store, services, saved) {
    val contacts: StateFlow<List<Contact>> =
        store.contacts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}
