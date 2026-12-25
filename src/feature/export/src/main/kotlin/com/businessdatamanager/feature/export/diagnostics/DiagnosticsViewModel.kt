package com.businessdatamanager.feature.export.diagnostics

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.DiagnosticsLog
import com.businessdatamanager.core.diagnostics.DiagnosticsReport
import com.businessdatamanager.core.export.ExportFileName
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.share.FileSharer
import com.businessdatamanager.core.share.ShareCache
import com.businessdatamanager.core.share.ShareMessage
import com.businessdatamanager.core.share.SharedFile
import com.businessdatamanager.feature.export.SharingViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface DiagnosticsUiState {
    data object Loading : DiagnosticsUiState

    data object Empty : DiagnosticsUiState

    data object Failed : DiagnosticsUiState

    /** @property text the content of [file], exactly as it is sent */
    data class Ready(val text: String, val file: File) : DiagnosticsUiState
}

/** The report that the page shows and sends. */
internal class DiagnosticsReports(
    private val log: DiagnosticsLog,
    private val cache: ShareCache,
    private val diagnostics: Diagnostics,
    private val clock: Clock
) {
    @Inject
    constructor(log: DiagnosticsLog, cache: ShareCache, diagnostics: Diagnostics) :
        this(log, cache, diagnostics, Clock.systemDefaultZone())

    private val mutableState = MutableStateFlow<DiagnosticsUiState>(DiagnosticsUiState.Loading)
    val state: StateFlow<DiagnosticsUiState> = mutableState.asStateFlow()

    suspend fun create() {
        mutableState.value = DiagnosticsUiState.Loading
        mutableState.value = withContext(Dispatchers.IO) {
            try {
                val entries = log.entries()
                if (entries.isEmpty()) DiagnosticsUiState.Empty else write(DiagnosticsReport.of(entries))
            } catch (e: IOException) {
                diagnostics.report(e, ERROR, CONTEXT)
                DiagnosticsUiState.Failed
            }
        }
    }

    private fun write(text: String): DiagnosticsUiState {
        val name = ExportFileName.diagnostics(DomainProperties.APP_SHORT_NAME, clock.instant(), clock.zone)
        return DiagnosticsUiState.Ready(text, cache.file(name).apply { writeText(text) })
    }

    private companion object {
        const val ERROR = "diagnostics.report.failed"
        const val CONTEXT = "diagnostics.report"
    }
}

/** Sends and saves the report; the default recipient is the support address. */
@HiltViewModel
internal class DiagnosticsViewModel @Inject constructor(
    private val reports: DiagnosticsReports,
    @param:ApplicationContext private val context: Context,
    sharer: FileSharer
) : SharingViewModel(sharer, reports.state.map { state -> MIME_TYPE.takeIf { state is DiagnosticsUiState.Ready } }) {
    val report: StateFlow<DiagnosticsUiState> = reports.state

    init {
        createAgain()
    }

    override suspend fun file(): SharedFile? {
        val ready = reports.state.value as? DiagnosticsUiState.Ready ?: return null
        val appName = context.applicationInfo.loadLabel(context.packageManager)
        return SharedFile(
            file = ready.file,
            mimeType = MIME_TYPE,
            kind = SharedItemKind.DIAGNOSTICS,
            isEncrypted = false,
            message = ShareMessage(
                subject = context.getString(R.string.about_contacts_subject, appName),
                body = null,
                recipient = DomainProperties.SUPPORT_EMAIL
            )
        )
    }

    override fun createAgain() {
        viewModelScope.launch { reports.create() }
    }

    companion object {
        const val MIME_TYPE = "text/plain"
    }
}
