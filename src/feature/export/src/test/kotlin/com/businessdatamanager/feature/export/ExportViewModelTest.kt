package com.businessdatamanager.feature.export

import android.os.Looper
import com.businessdatamanager.core.export.ExportRegion
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.settings.DefaultExportFormat
import com.businessdatamanager.core.settings.ExportFormatRegion
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.testing.FakeDiagnostics
import java.util.Locale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ExportViewModelTest {
    private val exports = FakeExports()
    private val remembered = FakeRememberedPassword()
    private var settings = FakeExportSettings(ExportSettings())
    private val locales = AppLocales(Locale.forLanguageTag("fr"), Locale.forLanguageTag("fr-CM"))

    private val operations = LongOperations()
    private val diagnostics = FakeDiagnostics()

    private fun viewModel(saved: ExportSettings = ExportSettings()): ExportViewModel {
        settings = FakeExportSettings(saved)
        return ExportViewModel(exports, settings, { locale, _ ->
            FakeTexts(locale)
        }, remembered, diagnostics, operations)
            .also { idle() }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun ExportViewModel.pressCreate() {
        create(locales)
        idle()
    }

    @Test
    fun theSavedDefaultsAreTheFirstChoice() {
        val vm = viewModel(ExportSettings(format = DefaultExportFormat.CSV, includePhotos = true, includeAudio = true))
        assertEquals(ExportChoices(ExportFormat.CSV, includePhotos = true, includeAudio = true), vm.state.value.choices)

        exports.request = request(attachments = null, hasAudio = false)
        val without = viewModel(ExportSettings(includePhotos = true, includeAudio = true))
        assertEquals(ExportChoices(), without.state.value.choices)
    }

    @Test
    fun theNoticeComesBeforeEveryUnprotectedExportUntilItIsTurnedOff() {
        val vm = viewModel()
        repeat(2) {
            vm.pressCreate()
            assertTrue(vm.state.value.noticeOpen)
            assertEquals(it, exports.jobs.size)
            vm.confirmNotice(locales, dontShowAgain = it == 1)
            idle()
        }
        vm.pressCreate()
        assertFalse(vm.state.value.noticeOpen)
        assertEquals(3, exports.jobs.size)
        assertNull(exports.jobs.last().password)
    }

    @Test
    fun nothingIsExportedWhileTheSettingsCannotBeRead() {
        val vm = viewModel(ExportSettings(isReadable = false))
        assertFalse(vm.state.value.isReadable)
        assertNull(vm.state.value.choices)

        settings.exportSettings.value = ExportSettings(encryptFiles = true)
        idle()
        vm.onChange(ExportChoices(password = "long enough password"))
        idle()
        assertTrue(vm.state.value.canCreate)
        settings.exportSettings.value = ExportSettings(isReadable = false, showPrivacyNotice = false)
        idle()
        vm.pressCreate()
        assertTrue(exports.jobs.isEmpty())
    }

    @Test
    fun dismissingTheNoticeExportsNothing() {
        val vm = viewModel()
        vm.pressCreate()
        vm.dismissNotice()
        idle()
        assertFalse(vm.state.value.noticeOpen)
        assertTrue(exports.jobs.isEmpty())
    }

    @Test
    fun anEncryptedExportNeedsALongEnoughPasswordAndNoNotice() {
        val vm = viewModel(ExportSettings(encryptFiles = true))
        vm.pressCreate()
        assertFalse(vm.state.value.canCreate)
        assertTrue(exports.jobs.isEmpty())

        vm.onChange(ExportChoices(password = "sample pw"))
        idle()
        vm.pressCreate()
        assertArrayEquals("sample pw".toCharArray(), exports.jobs.single().password)
        assertNull(remembered.password)
    }

    @Test
    fun aRememberedPasswordIsFilledInAndReplaced() {
        remembered.password = "first sample"
        val vm = viewModel(ExportSettings(encryptFiles = true, rememberPassword = true))
        assertEquals("first sample", vm.state.value.choices?.password)

        vm.generatePassword()
        idle()
        vm.pressCreate()
        assertEquals(exports.jobs.single().password?.concatToString(), remembered.password)
        assertEquals(16, remembered.password?.length)
    }

    @Test
    fun languageAndRegionFollowTheSettings() {
        val quiet = ExportSettings(showPrivacyNotice = false)
        val expected = listOf(
            quiet to ("fr" to ExportRegion.Localized(Locale.forLanguageTag("fr-CM"))),
            quiet.copy(language = "hi-Latn") to
                ("hi-Latn" to ExportRegion.Localized(Locale.forLanguageTag("hi-Latn-CM"))),
            quiet.copy(region = ExportFormatRegion.Region("IN")) to
                ("fr" to ExportRegion.Localized(Locale.forLanguageTag("fr-IN"))),
            quiet.copy(region = ExportFormatRegion.Machine) to ("fr" to ExportRegion.Machine)
        )
        expected.forEach { (saved, result) ->
            viewModel(saved).pressCreate()
            val options = exports.jobs.last().options
            assertEquals(result, options.texts.locale.toLanguageTag() to options.region)
        }
    }

    @Test
    fun anotherOperationBlocksTheExport() {
        val vm = viewModel()
        assertTrue(vm.state.value.canCreate)
        operations.start(LongOperation.BACKUP)
        idle()
        assertFalse(vm.state.value.canCreate)
    }
}
