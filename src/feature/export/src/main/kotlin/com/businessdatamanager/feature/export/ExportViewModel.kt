package com.businessdatamanager.feature.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.crypto.KeyManager
import com.businessdatamanager.core.crypto.PasswordVault
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.export.ExportController
import com.businessdatamanager.core.export.ExportJob
import com.businessdatamanager.core.export.ExportOptions
import com.businessdatamanager.core.export.ExportRegion
import com.businessdatamanager.core.export.ExportRequest
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.export.ExportTextsFactory
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.settings.ExportFormatRegion
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.ExportSettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The remembered export password (`PasswordVault`). */
internal interface RememberedPassword {
    suspend fun load(): CharArray?

    /** Not saving is no reason to fail the export: the password is asked again next time. */
    suspend fun save(password: CharArray)
}

@Module
@InstallIn(SingletonComponent::class)
internal object RememberedPasswordModule {
    @Provides
    fun provideRememberedPassword(vault: PasswordVault, keys: KeyManager): RememberedPassword = object :
        RememberedPassword {
        override suspend fun load() = vault.loadExportPassword()

        override suspend fun save(password: CharArray) {
            try {
                // Decrypting the stored data deletes the keys while no password is saved.
                keys.generateKeys()
                vault.saveExportPassword(password)
            } catch (_: IllegalStateException) {
                // Encryption was turned off meanwhile, or the keys cannot be used.
            } catch (_: IOException) {
                // The storage is full.
            }
        }
    }
}

/** What the user chose for this export only; starts from the saved defaults. */
internal data class ExportChoices(
    val format: ExportFormat = ExportFormat.XLSX,
    val includePhotos: Boolean = false,
    val includeAudio: Boolean = false,
    val password: String = ""
)

/**
 * @property request what is exported; `null` = nothing to export (the app was restarted)
 * @property choices `null` while the defaults load
 * @property encrypt "Encrypt exported and shared files" is on, so a password is asked
 * @property isReadable `false` = the settings cannot be read now, so nobody knows whether the file must be protected
 * @property isBlocked another long operation runs
 * @property noticeOpen the privacy notice waits for its confirmation
 */
internal data class ExportUiState(
    val request: ExportRequest?,
    val choices: ExportChoices? = null,
    val encrypt: Boolean = false,
    val isBlocked: Boolean = false,
    val noticeOpen: Boolean = false,
    val run: ExportState = ExportState.Idle,
    val isReadable: Boolean = true
) {
    val canCreate: Boolean
        get() = choices != null && isReadable && !isBlocked &&
            (!encrypt || choices.password.length >= ExportPassword.MIN_LENGTH)
}

/** The app language and the formatting locale at the moment the export starts. */
internal data class AppLocales(val language: Locale, val formatting: Locale)

/** The export screen (`claude/features/export.md`, *Export screen*). */
@HiltViewModel
internal class ExportViewModel @Inject constructor(
    private val runner: ExportController,
    private val settings: ExportSettingsRepository,
    private val texts: ExportTextsFactory,
    private val remembered: RememberedPassword,
    private val diagnostics: Diagnostics,
    operations: LongOperations
) : ViewModel() {
    private val choices = MutableStateFlow<ExportChoices?>(null)
    private val noticeOpen = MutableStateFlow(false)
    private val request = runner.request

    val state: StateFlow<ExportUiState> =
        combine(
            choices,
            noticeOpen,
            runner.state,
            settings.exportSettings,
            operations.running
        ) { choices, notice, run, settings, running ->
            val isBlocked = running != null && running != LongOperation.EXPORT
            ExportUiState(request, choices, settings.encryptFiles, isBlocked, notice, run, settings.isReadable)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ExportUiState(request, run = runner.state.value))

    init {
        viewModelScope.launch {
            // The screen says when they cannot be read, and loads them as soon as they can be.
            val saved = settings.exportSettings.first { it.isReadable }
            val password = if (saved.encryptFiles && saved.rememberPassword) remembered.load() else null
            choices.value = ExportChoices(
                format = ExportFormat.valueOf(saved.format.name),
                includePhotos = saved.includePhotos && request?.attachments != null,
                includeAudio = saved.includeAudio && request?.hasAudio == true,
                password = password?.concatToString().orEmpty()
            )
            password?.fill('\u0000')
        }
    }

    fun onChange(value: ExportChoices) {
        choices.value = value
    }

    fun generatePassword() = choices.update { it?.copy(password = ExportPassword.generate()) }

    /** Create file: an unprotected export shows the privacy notice first while it is on. */
    fun create(locales: AppLocales) {
        if (!state.value.canCreate) return
        viewModelScope.launch {
            val saved = settings.exportSettings.first()
            if (!saved.encryptFiles && saved.showPrivacyNotice) noticeOpen.value = true else start(saved, locales)
        }
    }

    fun confirmNotice(locales: AppLocales, dontShowAgain: Boolean) {
        noticeOpen.value = false
        viewModelScope.launch {
            if (dontShowAgain) {
                // The notice comes again when this fails; that must not stop the export.
                diagnostics.attempt("export.notice.save_failed", "export") {
                    settings.update { it.copy(showPrivacyNotice = false) }
                }
            }
            start(settings.exportSettings.first(), locales)
        }
    }

    fun dismissNotice() {
        noticeOpen.value = false
    }

    fun cancel() = runner.cancel()

    private suspend fun start(saved: ExportSettings, locales: AppLocales) {
        val chosen = choices.value
        if (request == null || chosen == null || !saved.isReadable) return
        val password = chosen.password.toCharArray().takeIf { saved.encryptFiles }
        if (password != null) {
            // Never unprotected while the setting is on, whatever the screen showed.
            if (password.size < ExportPassword.MIN_LENGTH) return
            if (saved.rememberPassword) remembered.save(password)
        }
        runner.start(
            ExportJob(
                request = request,
                format = chosen.format,
                options = options(saved, locales, request.title),
                includePhotos = chosen.includePhotos,
                includeAudio = chosen.includeAudio,
                password = password
            )
        )
    }

    private fun options(saved: ExportSettings, locales: AppLocales, title: Int): ExportOptions {
        val language = saved.language?.let(Locale::forLanguageTag) ?: locales.language
        val region = when (val region = saved.region) {
            ExportFormatRegion.Machine -> ExportRegion.Machine
            ExportFormatRegion.SameAsApp -> ExportRegion.Localized(language.inRegion(locales.formatting.country))
            is ExportFormatRegion.Region -> ExportRegion.Localized(language.inRegion(region.code))
        }
        return ExportOptions(
            texts = texts.create(language, title),
            region = region,
            zone = ZoneId.systemDefault(),
            createdAt = Instant.now(),
            delimiter = saved.delimiter,
            includeValueKeys = saved.includeValueKeys
        )
    }

    private fun Locale.inRegion(region: String): Locale =
        if (region.isEmpty()) this else Locale.Builder().setLocale(this).setRegion(region).build()
}
