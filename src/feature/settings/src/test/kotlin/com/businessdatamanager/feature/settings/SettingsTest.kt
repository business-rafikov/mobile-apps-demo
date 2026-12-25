package com.businessdatamanager.feature.settings

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.AutoLock
import com.businessdatamanager.core.settings.DefaultExportFormat
import com.businessdatamanager.core.settings.ExportFormatRegion
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.IconStyle
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.settings.ThemeMode
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeSettings
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.feature.settings.about.AboutActions
import java.io.IOException
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The entries of the Settings page and what they store (claude/features/settings.md). */
@RunWith(RobolectricTestRunner::class)
class SettingsTest {
    private val settings = FakeSettings()
    private val exports = FakeExportSettings()
    private val languages = mutableListOf<String?>()
    private val security = FakeSecuritySettings()
    private val encryption = FakeEncryption()
    private val diagnostics = FakeDiagnostics()
    private val asked = mutableListOf<String>()
    private val operations = LongOperations()
    private val domainSettings = FakeDomainSettings()
    private val domain = FakeDomain()
    private val vm =
        SettingsViewModel(settings, exports, security, encryption, operations, domain, domainSettings, diagnostics)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun groups(): List<SettingGroup> {
        idle()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val actions = SettingsActions(
            { languages += it },
            vm::setTheme,
            vm::setIconStyle,
            vm::setRegion,
            vm::setCurrency,
            vm::setFoldDiacritics,
            vm::updateExport,
            SecurityActions(
                allowEncryption = { asked += "allow $it" },
                encryptStoredData = { asked += "stored $it" },
                encryptBackups = vm::setEncryptBackups,
                rememberPassword = vm::setRememberPassword,
                forgetPassword = vm::forgetPassword,
                appLock = { asked += "lock $it" },
                autoLock = vm::setAutoLock,
                openScreenLockSettings = { asked += "system settings" }
            ),
            data = DataActions(
                keepRecords = { asked += "keep $it" },
                cleanupInterval = { asked += "interval $it" },
                deleteExpiredTasks = { asked += "tasks $it" },
                backupReminder = { asked += "reminder $it" },
                openBackup = { asked += "backup" },
                openRestore = { asked += "restore" },
                openHistory = { asked += "history" },
                deleteAll = { asked += "delete all" }
            ),
            about = AboutActions(
                openLegal = { asked += it.name },
                openContacts = { asked += "contacts" },
                openLicences = { asked += "licences" },
                openDiagnostics = { asked += "diagnostics" },
                clearDiagnostics = { asked += "clear" }
            ),
            domain = DomainSettingActions(vm::setDomainSetting, vm::setDomainSetting)
        )
        return SettingGroups(context, Locale.US, "fr", "Default subject", ABOUT, actions)
            .of(requireNotNull(vm.state.value))
    }

    private fun entry(name: String) = groups().flatMap { it.entries }.single { it.name == name }

    private fun value(name: String) = entry(name) as SettingEntry.Value

    private inline fun <reified T : SettingEditor> editor(name: String) = value(name).editor as T

    private fun choose(name: String, option: String) {
        editor<SettingEditor.Options>(name).options.single { it.label == option }.onSelect()
        idle()
        assertEquals(option, value(name).value)
    }

    @Test
    fun theGeneralEntriesStoreTheirValue() {
        choose("Theme", "Dark")
        assertEquals(ThemeMode.DARK, settings.themeMode.value)
        choose("Icon style", "Black and white")
        assertEquals(IconStyle.BLACK_AND_WHITE, settings.iconStyle.value)

        editor<SettingEditor.Region>("Region format").onSelect("KE")
        assertEquals("Kenya", value("Region format").value)
        editor<SettingEditor.Region>("Region format").onSelect("")
        assertEquals("System default", value("Region format").value)
        assertNull(settings.regionFormat.value)

        editor<SettingEditor.CurrencyChoice>("Currency").onSelect("KES")
        idle()
        assertEquals(Currency.getInstance("KES"), settings.currency.value)

        assertEquals("Français", value("App language").value)
        editor<SettingEditor.Language>("App language").onSelect(null)
        assertEquals(listOf<String?>(null), languages)
    }

    @Test
    fun theExportEntriesStoreTheirValue() {
        choose("Default format", "Simple table (CSV)")
        choose("CSV delimiter", "Tab")
        editor<SettingEditor.Region>("Export region format").onSelect("machine")
        assertEquals("For computers (ISO)", value("Export region format").value)
        editor<SettingEditor.Language>("Export language").onSelect("fr")
        editor<SettingEditor.TextInput>("Default email recipient").onSave("office@example.com")
        assertEquals("Default subject", value("Email subject").value)
        editor<SettingEditor.TextInput>("Email subject").onSave("Report")
        listOf("Include photos", "Include audio clips", "Include value codes").forEach {
            (entry(it) as SettingEntry.Toggle).onChange(true)
        }
        (entry("Show privacy notice before export") as SettingEntry.Toggle).onChange(false)
        idle()
        assertEquals(
            ExportSettings(
                format = DefaultExportFormat.CSV,
                delimiter = '\t',
                includePhotos = true,
                includeAudio = true,
                language = "fr",
                region = ExportFormatRegion.Machine,
                includeValueKeys = true,
                emailRecipient = "office@example.com",
                subjectTemplate = "Report",
                showPrivacyNotice = false
            ),
            exports.exportSettings.value
        )
        editor<SettingEditor.TextInput>("Email subject").onSave(null)
        assertEquals("Default subject", value("Email subject").value)
    }

    @Test
    fun theFilterFindsEntriesByNameAndHidesEmptyGroups() {
        val search = TextSearch(Locale.US, foldDiacritics = true)
        val found = groups().matching("région", search)
        assertEquals(listOf("General", "Export"), found.map { it.title })
        assertEquals(listOf("Region format", "Export region format"), found.flatMap { it.entries }.map { it.name })
        assertTrue(groups().matching("xyz", search).isEmpty())
        assertEquals(6, groups().matching(" ", search).size)
        assertTrue("the warning stays above the settings", groups().matching("backups", search).single().isSecurity)
    }

    @Test
    fun theDomainsOwnSectionStoresItsValuesAndStandsBeforeAbout() {
        assertEquals(listOf("Tasks", "About"), groups().takeLast(2).map { it.title })
        assertTrue(toggle("Choose photos").checked)
        toggle("Choose photos").onChange(false)
        idle()
        assertFalse(toggle("Choose photos").checked)
        assertEquals("No", value("Items").value)
        choose("Items", "Yes")
    }

    @Test
    fun aSettingThatCannotBeSavedIsSaidAndRecorded() = runBlocking {
        exports.error = IOException("ENOSPC")
        vm.updateExport { it.copy(includePhotos = true) }
        idle()
        assertEquals(R.string.errors_storage_full, vm.messages.first())
        assertEquals(1, diagnostics.codes.size)
    }

    @Test
    fun aDomainWithoutSettingsHasNoSection() {
        domain.settings = null
        val plain =
            SettingsViewModel(settings, exports, security, encryption, operations, domain, domainSettings, diagnostics)
        idle()
        assertNull(requireNotNull(plain.state.value).domain)
    }

    @Test
    fun theSearchEntryTurnsAccentsOnAndOff() {
        (entry("Search ignores accents") as SettingEntry.Toggle).onChange(false)
        idle()
        assertFalse(settings.diacriticInsensitiveSearch.value)
    }

    private fun toggle(name: String) = entry(name) as SettingEntry.Toggle

    @Test
    fun theEncryptionSettingsNeedAllowEncryption() {
        val dependent = listOf(
            "Encrypt stored data",
            "Encrypt exported and shared files",
            "Encrypt backups",
            "Remember export password"
        )
        dependent.forEach {
            assertFalse(it, toggle(it).enabled)
            assertEquals("First turn on: Allow encryption", toggle(it).hint)
        }
        assertTrue("App lock is no encryption", toggle("App lock").enabled)

        security.securitySettings.value = SecuritySettings(allowEncryption = true, encryptBackups = true)
        dependent.forEach {
            assertTrue(it, toggle(it).enabled)
            assertNull(toggle(it).hint)
        }
        toggle("Encrypt exported and shared files").onChange(true)
        toggle("Encrypt backups").onChange(false)
        toggle("Remember export password").onChange(true)
        idle()
        assertTrue(exports.exportSettings.value.encryptFiles)
        assertFalse(security.securitySettings.value.encryptBackups)
        assertEquals(true, encryption.remembered)
    }

    @Test
    fun theSensitiveSwitchesAskFirst() {
        security.securitySettings.value = SecuritySettings(allowEncryption = true)
        toggle("Allow encryption").onChange(false)
        toggle("Encrypt stored data").onChange(true)
        toggle("App lock").onChange(true)
        idle()
        assertEquals(listOf("allow false", "stored true", "lock true"), asked)
        assertEquals(SecuritySettings(allowEncryption = true), security.securitySettings.value)
    }

    @Test
    fun onlyChangedStoredDataNeedsARestart() {
        vm.disallowEncryption()
        idle()
        assertEquals(1, encryption.disallowed)
        assertFalse(vm.restart.value)

        encryption.storageEncrypted = true
        vm.disallowEncryption()
        idle()
        assertTrue(vm.restart.value)

        vm.encryptStoredData(true)
        idle()
        assertEquals(true, encryption.requested)
    }

    /** The app restarts for the change, which would end a running export or backup. */
    @Test
    fun theStoredDataStaysAsItIsWhileALongOperationRuns() {
        security.securitySettings.value = SecuritySettings(allowEncryption = true)
        operations.start(LongOperation.BACKUP)
        listOf("Allow encryption", "Encrypt stored data").forEach {
            assertFalse(it, toggle(it).enabled)
            assertTrue(requireNotNull(toggle(it).hint).startsWith("Another task"))
        }
        assertTrue(toggle("Encrypt backups").enabled)
        vm.encryptStoredData(true)
        vm.disallowEncryption()
        idle()
        assertNull(encryption.requested)
        assertFalse(vm.restart.value)

        operations.end(LongOperation.BACKUP)
        assertTrue(toggle("Encrypt stored data").enabled)
    }

    @Test
    fun theDataEntriesPassTheirValueOn() {
        listOf("Create backup", "Restore from backup", "Delete all data").forEach {
            (entry(it) as SettingEntry.Action).onClick()
        }
        assertEquals("Forever", value("Keep records for").value)
        val keep = editor<SettingEditor.KeepRecords>("Keep records for")
        assertEquals(
            listOf("Forever", "30 days", "90 days", "1 year", "2 years", "5 years", "10 years"),
            keep.options.map { it.label }
        )
        keep.options[3].onSelect()
        keep.onCustomDays(45)
        assertEquals("Weekly", value("Delete expired records").value)
        editor<SettingEditor.Options>("Delete expired records").options.last().onSelect()
        toggle("Delete expired tasks").onChange(true)
        assertEquals("30 days", value("Backup reminder").value)
        editor<SettingEditor.Options>("Backup reminder").options.first().onSelect()
        assertEquals(
            listOf("backup", "restore", "delete all", "keep P1Y", "keep P45D", "interval MONTHLY", "tasks true") +
                "reminder OFF",
            asked
        )
    }

    @Test
    fun theAboutEntriesOpenTheirPagesAndShowTheBuild() {
        listOf(
            "Terms of Use",
            "Privacy Policy",
            "Developer contacts",
            "Open-source licenses",
            "Send diagnostics",
            "Clear diagnostics log"
        ).forEach { (entry(it) as SettingEntry.Action).onClick() }
        assertEquals(listOf("TERMS", "PRIVACY", "contacts", "licences", "diagnostics", "clear"), asked)
        assertEquals("1.2.3", (entry("App version") as SettingEntry.Info).value)
        assertNull((entry("© 2026 Example Ltd. All rights reserved.") as SettingEntry.Info).value)
    }

    @Test
    fun aSavedPasswordCanBeForgottenAndWarnsWithoutAppLock() {
        security.securitySettings.value = SecuritySettings(allowEncryption = true)
        encryption.hasSavedPassword.value = true
        assertTrue(requireNotNull(toggle("Remember export password").hint).startsWith("Anyone who can open this app"))
        security.securitySettings.value = SecuritySettings(allowEncryption = true, appLock = true)
        assertNull(toggle("Remember export password").hint)
        (entry("Forget saved password") as SettingEntry.Action).onClick()
        idle()
        assertTrue(groups().flatMap { it.entries }.none { it.name == "Forget saved password" })
    }

    @Test
    fun appLockNeedsAScreenLock() {
        choose("Auto-lock after", "15 minutes")
        assertEquals(AutoLock.FIFTEEN_MINUTES, security.securitySettings.value.autoLock)
        choose("Auto-lock after", "Immediately")

        vm.setHasScreenLock(false)
        assertFalse(toggle("App lock").enabled)
        assertTrue(requireNotNull(toggle("App lock").hint).startsWith("App lock needs a screen lock"))
        (entry("Open settings") as SettingEntry.Action).onClick()
        assertEquals(listOf("system settings"), asked)
    }

    @Test
    fun missingKeysLeaveThePasswordForgotten() {
        encryption.keysFail = true
        vm.setRememberPassword(true)
        idle()
        assertNull(encryption.remembered)
        assertEquals(listOf("settings.encryption.keys_failed"), diagnostics.codes)
    }
}
