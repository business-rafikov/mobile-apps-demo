package com.businessdatamanager.feature.settings

import android.content.pm.ApplicationInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.ExpiredCount
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.DomainSettings
import com.businessdatamanager.core.settings.DataSettings
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.search.TextSearch
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.businessdatamanager.feature.settings.about.AboutActions
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Currency
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Settings page (claude/dev/testing.md). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class SettingsScreenshotTest {
    private val screen = ScreenCapture("settings_")

    @Test
    @Config(qualifiers = "w360dp-h3200dp-xhdpi")
    fun page() = capture("page")

    @Test
    fun pageDark() = capture("page_dark", night = true)

    @Test
    fun pageRtl() = capture("page_rtl", rtl = true)

    @Test
    fun pageFont2x() = capture("page_font_2x", fontScale = 2f)

    @Test
    fun pageLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("page_$tag", rtl = tag == "ar")
    }

    @Test
    fun filtered() = capture("filtered", filter = "region")

    @Test
    fun noMatch() = capture("no_match", filter = "xyz")

    // The page with the warning about encryption laws (claude/features/storage-encryption.md).
    @Test
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    fun security() = capture("security", security = ALLOWED)

    @Test
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    fun securityDark() = capture("security_dark", night = true, security = SecurityState())

    @Test
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    fun securityRtl() = capture("security_rtl", rtl = true, security = NO_SCREEN_LOCK)

    @Test
    @Config(qualifiers = "w360dp-h2600dp-xhdpi")
    fun securityFont2x() = capture("security_font_2x", fontScale = 2f, security = ALLOWED)

    @Test
    fun domainSection() = capture("domain", domain = SAMPLE_SETTINGS)

    @Test
    fun securityDialogs() {
        listOf(SecurityChange.DISALLOW, SecurityChange.ENCRYPT, SecurityChange.DECRYPT).forEach { change ->
            captureRoboImage("src/test/screenshots/settings_security_${change.name.lowercase(Locale.ROOT)}.png") {
                BusinessDataManagerTheme(darkTheme = false) {
                    SecurityDialog(change, restarts = true, onConfirm = {}, onDismiss = {})
                }
            }
        }
    }

    @Test
    fun dataQuestions() = mapOf(
        "expire" to EXPIRE,
        "expire_failed" to EXPIRE.copy(failed = true),
        "delete_all" to DataQuestion.DeleteAll(),
        "delete_all_again" to DataQuestion.DeleteAll(again = true)
    ).forEach { (name, question) -> dialog("data_$name") { Question(question) } }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun dataQuestionRtl() {
        // Set by the manifest of the app; a dialog takes its direction from the window, not from the composition.
        RuntimeEnvironment.getApplication().applicationInfo.flags += ApplicationInfo.FLAG_SUPPORTS_RTL
        dialog("data_expire_rtl") { Question(EXPIRE) }
    }

    @Test
    fun dataQuestionFont2x() = dialog("data_expire_font_2x", fontScale = 2f) { Question(EXPIRE) }

    @Test
    fun keepRecords() = dialog("data_keep") {
        val options = listOf("Forever", "30 days", "90 days").map { Option(it, selected = false) {} }
        KeepRecordsDialog("Keep records for", SettingEditor.KeepRecords(options, customDays = 45) {}, onClose = {})
    }

    @Composable
    private fun Question(question: DataQuestion) =
        DataQuestionDialog(question, onConfirm = {}, onDismiss = {}, onBackup = {})

    private fun dialog(name: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(fontScale)
        captureRoboImage("src/test/screenshots/settings_$name.png") {
            BusinessDataManagerTheme(darkTheme = false) { content() }
        }
    }

    private fun capture(
        name: String,
        night: Boolean = false,
        rtl: Boolean = false,
        fontScale: Float = 1f,
        filter: String = "",
        domain: DomainSettings? = null,
        security: SecurityState? = null
    ) {
        val state = SettingsState(
            GeneralSettings(currency = Currency.getInstance("EUR")),
            ExportSettings(),
            security ?: SecurityState(),
            domain = domain
        )
        val actions =
            SettingsActions(
                {
                }, {
                }, {
                }, {
                }, {
                }, {
                }, {
                },
                SecurityActions({
                }, {
                }, {
                }, {
                }, {
                }, {
                }, {
                }, {
                }),
                DATA_ACTIONS, ABOUT_ACTIONS,
                DomainSettingActions({
                        _,
                        _
                    ->
                }, { _, _ -> })
            )
        screen(name, night, rtl, fontScale) {
            SettingsScreen(
                title = stringResource(R.string.home_section_settings),
                navigation = SectionNavigation(onBack = {}, onHome = {}),
                groups = SettingGroups(LocalContext.current, Locale.US, null, SUBJECT, ABOUT, actions).of(state)
                    .filter { security == null || it.isSecurity }
                    .filter { domain == null || it.title == "Tasks" },
                search = TextSearch(Locale.US, foldDiacritics = true),
                foldDiacritics = true,
                initialFilter = filter
            )
        }
    }

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val ABOUT_ACTIONS = AboutActions({}, {}, {}, {}, {})
        val DATA_ACTIONS = DataActions({}, {}, {}, {}, {}, {}, {}, {})
        val EXPIRE = DataQuestion.Expire(
            DataSettings(deleteExpiredTasks = true),
            ExpiredCount(items = 1234, tasks = 56)
        )

        val ALLOWED = SecurityState(
            SecuritySettings(allowEncryption = true, encryptBackups = true, appLock = false),
            hasSavedPassword = true
        )
        val NO_SCREEN_LOCK = SecurityState(hasScreenLock = false)

        const val SUBJECT = "Business Data Manager – data export, Dec 24, 2026"
    }
}
