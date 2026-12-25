package com.businessdatamanager.feature.settings

import com.businessdatamanager.core.data.ExpiredCount
import com.businessdatamanager.core.data.Retention
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.DomainSetting
import com.businessdatamanager.core.model.domain.DomainSettingValues
import com.businessdatamanager.core.model.domain.DomainSettings
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.settings.AutoLock
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.settings.DataSettingsRepository
import com.businessdatamanager.core.settings.DomainSettingsRepository
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.ExportSettingsRepository
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import com.businessdatamanager.core.ui.legal.LegalDocument
import com.businessdatamanager.feature.settings.about.AboutFacts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** What the About section of the tests shows. */
internal val ABOUT = AboutFacts(listOf(LegalDocument.TERMS, LegalDocument.PRIVACY), "1.2.3", 2026, "Example Ltd")

internal class FakeExportSettings : ExportSettingsRepository {
    override val exportSettings = MutableStateFlow(ExportSettings())
    var error: Exception? = null

    override suspend fun update(transform: (ExportSettings) -> ExportSettings) {
        error?.let { throw it }
        exportSettings.update(transform)
    }
}

internal class FakeSecuritySettings : SecuritySettingsRepository {
    override val securitySettings = MutableStateFlow(SecuritySettings())

    override suspend fun setEncryptBackups(enabled: Boolean) = securitySettings.update {
        it.copy(encryptBackups = enabled)
    }

    override suspend fun setAppLock(enabled: Boolean) = securitySettings.update { it.copy(appLock = enabled) }

    override suspend fun setAutoLock(value: AutoLock) = securitySettings.update { it.copy(autoLock = value) }

    override suspend fun disallowEncryption() = securitySettings.update { SecuritySettings() }

    override suspend fun confirmReset() = error("unused")
}

internal class FakeEncryption : EncryptionControl {
    override val hasSavedPassword = MutableStateFlow(false)
    var requested: Boolean? = null
    var storageEncrypted = false
    var disallowed = 0
    var remembered: Boolean? = null
    var keysFail = false

    override suspend fun requestStorage(encrypt: Boolean) {
        requested = encrypt
    }

    override suspend fun disallow(): Boolean {
        disallowed++
        return storageEncrypted
    }

    override suspend fun setRememberPassword(remember: Boolean) {
        check(!keysFail)
        remembered = remember
    }

    override suspend fun forgetPassword() {
        hasSavedPassword.value = false
    }
}

internal class FakeDataSettings(initial: DataSettings = DataSettings()) : DataSettingsRepository {
    override val dataSettings = MutableStateFlow(initial)
    var error: Exception? = null

    override suspend fun update(transform: (DataSettings) -> DataSettings) {
        error?.let { throw it }
        dataSettings.update(transform)
    }

    override suspend fun resetAll() = error("unused")
}

internal class FakeExpiredData : ExpiredData {
    val runs = mutableListOf<Retention?>()
    var count = ExpiredCount(items = 3, tasks = 2)
    var error: Exception? = null

    override suspend fun count(retention: Retention) = count

    override suspend fun delete(retention: Retention?) {
        error?.let { throw it }
        runs += retention
    }
}

/** Labels reuse common strings. */
internal val SAMPLE_SETTINGS = DomainSettings(
    title = TextRes(R.string.home_section_tasks),
    settings = listOf(
        DomainSetting.Toggle("photos", TextRes(R.string.capture_photo_choose), default = true),
        DomainSetting.Choice(
            "items",
            TextRes(R.string.home_section_items),
            listOf(
                ChoiceOption("yes", TextRes(R.string.form_boolean_yes)),
                ChoiceOption("no", TextRes(R.string.form_boolean_no))
            ),
            default = "no"
        )
    )
)

internal class FakeDomainSettings : DomainSettingsRepository {
    private val stored = MutableStateFlow(emptyMap<String, String>())
    override val domainSettings = stored.map(::DomainSettingValues)

    override suspend fun set(setting: DomainSetting.Toggle, value: Boolean) =
        stored.update { it + (setting.id to value.toString()) }

    override suspend fun set(setting: DomainSetting.Choice, key: String) = stored.update { it + (setting.id to key) }
}

internal class FakeDomain : DomainConfig {
    override var settings: DomainSettings? = SAMPLE_SETTINGS
    override val domainId = "test"
    override val fields = emptyList<Nothing>()
    override val calculations = emptyList<Nothing>()
    override val exportProfiles = emptyMap<ExportFormat, ExportProfile>()
    override val retentionDateField = null
    override val photoPolicy = PhotoPolicy(minCount = 0, maxCount = 1)
    override val audioPolicy = null
    override val listFields = emptyList<Nothing>()
    override val sortOptions = emptyList<Nothing>()
    override val filters = emptyList<Nothing>()
    override val searchFields = emptyList<Nothing>()
}
