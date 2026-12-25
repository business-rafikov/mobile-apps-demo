package com.businessdatamanager.feature.export

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.businessdatamanager.core.export.ExportPhase
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.share.MessengerTarget
import com.businessdatamanager.core.share.ShareApp
import com.businessdatamanager.core.share.ShareApps
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.io.RandomAccessFile
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The export screen in its states (claude/dev/testing.md); the values are generated. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class ExportScreenshotTest {
    private val capture = ScreenCapture("export_")

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val largeFile by lazy {
        folder.newFile("large.zip").also { file -> RandomAccessFile(file, "rw").use { it.setLength(31_000_000) } }
    }

    /** A file that does not exist shows a size of 0. */
    private fun ready(file: File) = choices.copy(run = ExportState.Ready(exported(file)))

    private val choices = ExportUiState(request(), ExportChoices(includePhotos = true))
    private val running = ExportState.Running(OperationProgress(ExportPhase.RECORDS, 42, 100, true), 529, 1_260)

    @Test
    fun choices() = capture("choices") { Screen(choices) }

    @Test
    fun choicesDark() = capture("choices_dark", night = true) { Screen(choices) }

    @Test
    fun choicesRtl() = capture("choices_rtl", rtl = true) { Screen(choices) }

    @Test
    fun choicesLargestFont() = capture("choices_font_2x", fontScale = 2f) { Screen(choices) }

    @Test
    fun choicesLanguages() = LANGUAGES.forEach { (tag, qualifier) ->
        RuntimeEnvironment.setQualifiers("+$qualifier")
        capture("choices_$tag", rtl = tag == "ar") { Screen(choices) }
    }

    @Test
    @Config(qualifiers = "w360dp-h900dp-xhdpi")
    fun password() = capture("password") {
        Screen(choices.copy(encrypt = true, choices = ExportChoices(password = "Sample12")))
    }

    @Test
    fun notice() = capture("notice") { Screen(choices.copy(noticeOpen = true)) }

    @Test
    fun running() = capture("running") { Screen(choices.copy(run = running)) }

    @Test
    fun noSpace() = capture("no_space") {
        Screen(choices.copy(run = ExportState.Failed(missingBytes = 12_000_000)))
    }

    @Test
    fun ready() = capture("ready") { Screen(ready(File("sample.xlsx"))) }

    @Test
    fun readyRtlLargestFont() = capture("ready_rtl_font_2x", rtl = true, fontScale = 2f) {
        Screen(ready(File("sample.xlsx")))
    }

    @Test
    fun largeFileWithoutOtherApps() = capture("ready_large") {
        Screen(ready(largeFile), ShareUiState(saving = true))
    }

    @Test
    fun twoAppsOfOneService() {
        compose.setContent { BusinessDataManagerTheme { Screen(ready(File("sample.xlsx"))) } }
        compose.onNodeWithText("WhatsApp").performClick()
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/export_two_apps.png")
    }

    @Composable
    private fun Screen(state: ExportUiState, share: ShareUiState = SHARE) = ExportScreen(
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = state,
        securityName = "Settings",
        actions = ExportActions({}, {}, {}, {}, {}, {}, {}),
        share = share,
        shareActions = ShareActions({}, {})
    )

    private companion object {
        /** Image name to resource qualifier: the languages every main screen is captured in. */
        val LANGUAGES = mapOf("pseudo" to "en-rXA", "ar" to "ar-ldrtl", "hi" to "hi", "hi_latn" to "b+hi+Latn")

        val SHARE = ShareUiState(
            ShareApps(
                hasEmail = true,
                messengers = mapOf(
                    MessengerTarget.WHATSAPP to
                        listOf(ShareApp("com.whatsapp", "WhatsApp"), ShareApp("com.whatsapp.w4b", "WA Business")),
                    MessengerTarget.TELEGRAM to listOf(ShareApp("org.telegram.messenger", "Telegram"))
                )
            )
        )
    }
}
