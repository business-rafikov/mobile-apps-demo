package com.businessdatamanager.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.DomainSetting
import com.businessdatamanager.core.model.domain.DomainSettingValues
import com.businessdatamanager.core.model.domain.DomainSettings
import com.businessdatamanager.core.settings.AutoLock
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.settings.DomainSettingsRepository
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.ExportSettingsRepository
import com.businessdatamanager.core.settings.IconStyle
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.util.Currency
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property region the chosen region format; `null` = System default */
internal data class GeneralSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val iconStyle: IconStyle = IconStyle.MULTICOLORED,
    val region: String? = null,
    val currency: Currency? = null,
    val foldDiacritics: Boolean = true
)

/**
 * @property hasSavedPassword an export password is kept on the device
 * @property hasScreenLock App lock is possible
 * @property isBusy an export, backup or restore runs, so the stored data cannot be encrypted or decrypted now
 */
internal data class SecurityState(
    val settings: SecuritySettings = SecuritySettings(),
    val hasSavedPassword: Boolean = false,
    val hasScreenLock: Boolean = true,
    val isBusy: Boolean = false
)

internal data class SettingsState(
    val general: GeneralSettings,
    val export: ExportSettings,
    val security: SecurityState = SecurityState(),
    val data: DataSettings = DataSettings(),
    val domain: DomainSettings? = null,
    val domainValues: DomainSettingValues = DomainSettingValues()
)

/** The Settings page (`claude/features/settings.md`); every change is stored at once. */
@HiltViewModel
@Suppress("TooManyFunctions") // One function per setting.
internal class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val exports: ExportSettingsRepository,
    private val security: SecuritySettingsRepository,
    private val encryption: EncryptionControl,
    private val operations: LongOperations,
    private val domain: DomainConfig,
    private val domainSettings: DomainSettingsRepository,
    private val diagnostics: Diagnostics
) : ViewModel() {
    private val writes = SettingWrites(diagnostics)

    /** Messages about settings that could not be saved. */
    val messages: Flow<Int> = writes.messages

    private val hasScreenLock = MutableStateFlow(true)
    private val mutableRestart = MutableStateFlow(false)

    /** The app must be started again: only then no database is open and the stored data can be changed. */
    val restart: StateFlow<Boolean> = mutableRestart.asStateFlow()

    /** `null` while the settings load. */
    val state: StateFlow<SettingsState?> = combine(
        combine(
            settings.themeMode,
            settings.iconStyle,
            settings.regionFormat,
            settings.currency,
            settings.diacriticInsensitiveSearch,
            ::GeneralSettings
        ),
        exports.exportSettings,
        combine(
            security.securitySettings,
            encryption.hasSavedPassword,
            hasScreenLock,
            operations.running.map { it != null },
            ::SecurityState
        ),
        domainSettings.domainSettings
    ) { general, export, security, domainValues ->
        SettingsState(general, export, security, domain = domain.settings, domainValues = domainValues)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setTheme(value: ThemeMode) = change { settings.setThemeMode(value) }

    fun setIconStyle(value: IconStyle) = change { settings.setIconStyle(value) }

    fun setRegion(value: String?) = change { settings.setRegionFormat(value) }

    fun setCurrency(value: Currency) = change { settings.setCurrency(value) }

    fun setFoldDiacritics(value: Boolean) = change { settings.setDiacriticInsensitiveSearch(value) }

    fun updateExport(transform: (ExportSettings) -> ExportSettings) = change { exports.update(transform) }

    /** The user can set a screen lock while the app is in the background. */
    fun setHasScreenLock(value: Boolean) {
        hasScreenLock.value = value
    }

    /** Only after the user confirmed the dialog of "Allow encryption". */
    fun allowEncryption() = change { settings.allowEncryption(Instant.now()) }

    /** Only after the confirmation and the device authentication. */
    fun disallowEncryption() = change {
        if (operations.running.value == null && encryption.disallow()) mutableRestart.value = true
    }

    /** Only after the confirmation, and to decrypt also the device authentication. */
    fun encryptStoredData(encrypt: Boolean) = change {
        if (operations.running.value == null) {
            encryption.requestStorage(encrypt)
            mutableRestart.value = true
        }
    }

    fun setEncryptBackups(value: Boolean) = change { security.setEncryptBackups(value) }

    fun setRememberPassword(value: Boolean) = change {
        try {
            encryption.setRememberPassword(value)
        } catch (e: IllegalStateException) {
            // Without keys nothing can be remembered: the switch stays off.
            diagnostics.report(e, ERROR_KEYS, CONTEXT)
        }
    }

    fun forgetPassword() = change { encryption.forgetPassword() }

    /** Only after the device authentication. */
    fun setAppLock(value: Boolean) = change { security.setAppLock(value) }

    fun setAutoLock(value: AutoLock) = change { security.setAutoLock(value) }

    fun setDomainSetting(setting: DomainSetting.Toggle, value: Boolean) = change { domainSettings.set(setting, value) }

    fun setDomainSetting(setting: DomainSetting.Choice, key: String) = change { domainSettings.set(setting, key) }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch { writes.run(action) }
    }

    private companion object {
        const val ERROR_KEYS = "settings.encryption.keys_failed"
        const val CONTEXT = "settings.security"
    }
}
