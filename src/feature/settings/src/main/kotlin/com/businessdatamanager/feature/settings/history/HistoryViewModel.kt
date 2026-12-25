package com.businessdatamanager.feature.settings.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.ExportLogEntry
import com.businessdatamanager.core.data.ExportLogStore
import com.businessdatamanager.core.data.SharingLogEntry
import com.businessdatamanager.core.data.SharingLogStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Settings → Data → Exported and shared files; it only reads the logs. */
@HiltViewModel
internal class HistoryViewModel(exports: Flow<List<ExportLogEntry>>, shares: Flow<List<SharingLogEntry>>) :
    ViewModel() {
    @Inject
    constructor(exports: ExportLogStore, shares: SharingLogStore) : this(exports.observeAll(), shares.observeAll())

    /** `null` while the logs are read. */
    val entries: StateFlow<List<HistoryEntry>?> =
        combine(exports, shares, ::fileHistory).stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
