package com.businessdatamanager.feature.export

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.export.SharedExports
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.ExportSettingsRepository
import com.businessdatamanager.core.share.FileSharer
import com.businessdatamanager.core.share.SaveResult
import com.businessdatamanager.core.share.ShareApps
import com.businessdatamanager.core.share.ShareResult
import com.businessdatamanager.core.share.SharedFile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the user sends the finished file. */
internal sealed interface ShareChoice {
    data object Email : ShareChoice

    data class App(val packageName: String) : ShareChoice

    data object More : ShareChoice
}

/** @property saving the file is being copied to the folder the user chose */
internal data class ShareUiState(val apps: ShareApps = ShareApps(), val saving: Boolean = false)

internal enum class ShareEvent(@StringRes val text: Int) {
    APP_MISSING(R.string.sharing_app_missing),
    EXPIRED(R.string.sharing_file_expired),
    SAVED(R.string.sharing_saved),
    SAVE_FAILED(R.string.sharing_save_failed)
}

/**
 * Sends and saves a finished file (`claude/features/sharing.md`).
 *
 * @param finished the MIME type of the finished file, which decides the apps that can receive it; `null` = none
 */
internal abstract class SharingViewModel(private val sharer: FileSharer, private val finished: Flow<String?>) :
    ViewModel() {
    private val mutableState = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = mutableState.asStateFlow()

    private val eventChannel = Channel<ShareEvent>(Channel.BUFFERED)
    val events: Flow<ShareEvent> = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch { finished.collect(::findApps) }
    }

    /** The finished file; `null` when there is none, e.g. after the app was restarted. */
    protected abstract suspend fun file(): SharedFile?

    /** Back to the choices, so the file can be created again. */
    protected abstract fun createAgain()

    /** @param activity opens the other app */
    fun share(activity: Context, choice: ShareChoice) {
        viewModelScope.launch {
            val file = file() ?: return@launch
            val result = when (choice) {
                ShareChoice.Email -> sharer.email(activity, file)
                is ShareChoice.App -> sharer.app(activity, file, choice.packageName)
                ShareChoice.More -> sharer.more(activity, file)
            }
            when (result) {
                ShareResult.OPENED -> Unit
                ShareResult.CHOOSER_INSTEAD -> eventChannel.send(ShareEvent.APP_MISSING)
                ShareResult.EXPIRED -> expired()
            }
        }
    }

    /** @param uri the document the user created for the file */
    fun save(uri: Uri) {
        if (state.value.saving) return
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = sharer.save(file(), uri)
            mutableState.update { it.copy(saving = false) }
            when (result) {
                SaveResult.SAVED -> eventChannel.send(ShareEvent.SAVED)
                SaveResult.FAILED -> eventChannel.send(ShareEvent.SAVE_FAILED)
                SaveResult.EXPIRED -> expired()
            }
        }
    }

    /** No app on this device can create a document. */
    fun cannotSave() {
        eventChannel.trySend(ShareEvent.SAVE_FAILED)
    }

    /** The screen is visible again, maybe after an app was installed or a chooser was closed. */
    fun onResume() {
        sharer.onReturned()
        viewModelScope.launch { findApps(finished.first()) }
    }

    private suspend fun findApps(mimeType: String?) {
        if (mimeType == null) return
        val apps = sharer.apps(mimeType)
        mutableState.update { it.copy(apps = apps) }
    }

    private suspend fun expired() {
        createAgain()
        eventChannel.send(ShareEvent.EXPIRED)
    }
}

/** The finished file of the export screen. */
@HiltViewModel
internal class ShareViewModel @Inject constructor(
    private val exports: ExportController,
    private val settings: ExportSettingsRepository,
    sharer: FileSharer,
    private val shared: SharedExports
) : SharingViewModel(sharer, exports.state.map { (it as? ExportState.Ready)?.file?.mimeType }) {
    override suspend fun file(): SharedFile? {
        val ready = exports.state.value as? ExportState.Ready ?: return null
        val saved = settings.exportSettings.first()
        return shared.shared(ready.file, saved.subjectTemplate, saved.emailRecipient)
    }

    override fun createAgain() {
        exports.request?.let(exports::prepare)
    }
}
