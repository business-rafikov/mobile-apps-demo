package com.businessdatamanager.feature.settings.storage

import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.R as UiR
import com.businessdatamanager.core.ui.openSystemSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
internal class StorageAlertViewModel @Inject constructor(private val forecast: StorageForecast) : ViewModel() {
    private val mutableFreeBytes = MutableStateFlow<Long?>(null)
    private var shownOn: LocalDate? = null

    /** The free bytes while the alert is shown. */
    val freeBytes: StateFlow<Long?> = mutableFreeBytes.asStateFlow()

    /** Whenever the main page becomes visible. An open alert stays for the day it belongs to. */
    fun check() {
        viewModelScope.launch {
            val today = forecast.today()
            val alert = forecast.check()
            if (alert != null || shownOn != today) mutableFreeBytes.value = alert
            shownOn = today
        }
    }

    fun close() {
        mutableFreeBytes.value = null
    }
}

/** The alert on the main page; nothing while there is enough storage. */
@Composable
fun StorageAlertBanner(onOpenDataSettings: () -> Unit) = StorageAlertBanner(hiltViewModel(), onOpenDataSettings)

@Composable
private fun StorageAlertBanner(viewModel: StorageAlertViewModel, onOpenDataSettings: () -> Unit) {
    val freeBytes by viewModel.freeBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleStartEffect(viewModel) {
        viewModel.check()
        onStopOrDispose { }
    }
    freeBytes?.let {
        StorageAlertCard(
            free = Formatter.formatShortFileSize(context, it),
            onOpenStorageSettings = { context.openSystemSettings(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) },
            onOpenDataSettings = onOpenDataSettings,
            onClose = viewModel::close
        )
    }
}

@Composable
internal fun StorageAlertCard(
    free: String,
    onOpenStorageSettings: () -> Unit,
    onOpenDataSettings: () -> Unit,
    onClose: () -> Unit
) = Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    modifier = Modifier.fillMaxWidth()
) {
    Row {
        Text(
            stringResource(R.string.data_storage_alert, free, stringResource(R.string.data_retention_keep)),
            Modifier.weight(1f).padding(start = 16.dp, top = 16.dp)
        )
        IconButton(onClick = onClose) {
            Icon(painterResource(UiR.drawable.ic_action_close), stringResource(R.string.data_storage_close))
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlertButton(R.string.data_storage_settings, onOpenStorageSettings)
            AlertButton(R.string.data_settings_open, onOpenDataSettings)
        }
    }
}

@Composable
private fun AlertButton(label: Int, onClick: () -> Unit) = TextButton(
    onClick = onClick,
    colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)
) { Text(stringResource(label)) }
