package com.businessdatamanager.feature.locations.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.Coordinates
import com.businessdatamanager.core.data.LocationLimits
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.forms.ItemPicker
import com.businessdatamanager.core.forms.RecordFormServices
import com.businessdatamanager.core.forms.RecordFormViewModel
import com.businessdatamanager.feature.locations.CoordinatesCodec
import com.businessdatamanager.feature.locations.LocationFields
import com.businessdatamanager.feature.locations.LocationStore
import com.businessdatamanager.feature.locations.position.PositionReader
import com.businessdatamanager.feature.locations.position.PositionSource
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

/** The location form (`claude/features/locations.md`, *Location form*). */
@HiltViewModel
internal class LocationFormViewModel @Inject constructor(
    store: LocationStore,
    services: RecordFormServices,
    val items: ItemPicker,
    val positions: PositionSource,
    saved: SavedStateHandle
) : RecordFormViewModel(LocationFields.form, store, services, saved) {
    val contacts: StateFlow<List<Contact>> = shown(store.contacts())
    val tasks: StateFlow<List<Task>> = shown(store.tasks())
    val categories: StateFlow<List<Category>> = shown(store.categories())

    private val failures = Channel<Unit>(Channel.BUFFERED)

    /** The device's position could not be determined. */
    val positionFailures: Flow<Unit> = failures.receiveAsFlow()

    val reading = PositionReader(viewModelScope, positions, ::onPosition)

    fun removeCoordinates(id: String) = onListChange(
        LocationFields.COORDINATES,
        encoded().filter { CoordinatesCodec.decode(it)?.id != id }
    )

    /** A running measurement ends first, so its best reading is saved too. */
    fun finishAndSave() {
        reading.finish()
        save()
    }

    private fun onPosition(result: Coordinates?) {
        if (result == null) {
            failures.trySend(Unit)
        } else if (encoded().size < LocationLimits.COORDINATES) {
            onListChange(LocationFields.COORDINATES, encoded() + CoordinatesCodec.encode(result))
        }
    }

    private fun encoded() = state.value.list(LocationFields.COORDINATES)

    private fun <T> shown(records: Flow<List<T>>) = records.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}
