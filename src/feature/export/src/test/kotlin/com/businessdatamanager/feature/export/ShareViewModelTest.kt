package com.businessdatamanager.feature.export

import android.net.Uri
import android.os.Looper
import com.businessdatamanager.core.export.ExportState
import com.businessdatamanager.core.export.SharedExports
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.share.SaveResult
import com.businessdatamanager.core.share.ShareResult
import com.businessdatamanager.core.share.ShareTexts
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShareViewModelTest {
    private val context = RuntimeEnvironment.getApplication()
    private val exports = FakeExports()
    private val sharer = FakeSharer()
    private val settings = FakeExportSettings(ExportSettings(emailRecipient = "name@example.com"))
    private val events = mutableListOf<ShareEvent>()

    private fun viewModel(ready: Boolean = true): ShareViewModel {
        if (ready) exports.state.value = ExportState.Ready(exported(File("data.xlsx")))
        val shared = SharedExports(ShareTexts(context, R.string.common_action_export)) { _, _ -> "id" }
        return ShareViewModel(exports, settings, sharer, shared).also { vm ->
            CoroutineScope(Dispatchers.Main).launch { vm.events.collect { events += it } }
            idle()
        }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun theFinishedFileGoesToTheChosenApp() {
        val vm = viewModel()
        assertTrue(vm.state.value.apps.hasEmail)
        listOf(ShareChoice.Email, ShareChoice.App("com.whatsapp"), ShareChoice.More).forEach { vm.share(context, it) }
        idle()
        assertEquals(listOf("email", "com.whatsapp", "more"), sharer.calls.map { it.first })
        assertEquals("name@example.com", sharer.calls.first().second?.message?.recipient)
        assertTrue(events.isEmpty())
    }

    @Test
    fun aMissingAppIsReported() {
        val vm = viewModel()
        sharer.result = ShareResult.CHOOSER_INSTEAD
        vm.share(context, ShareChoice.Email)
        idle()
        assertEquals(listOf(ShareEvent.APP_MISSING), events)
    }

    @Test
    fun anExpiredFileLeadsBackToTheChoices() {
        val vm = viewModel()
        sharer.result = ShareResult.EXPIRED
        vm.share(context, ShareChoice.More)
        idle()
        assertEquals(listOf(ShareEvent.EXPIRED), events)
        assertEquals(ExportState.Idle, exports.state.value)
    }

    @Test
    fun savingEndsWithItsResult() {
        val vm = viewModel()
        listOf(SaveResult.SAVED, SaveResult.FAILED).forEach {
            sharer.saved = it
            vm.save(Uri.EMPTY)
            idle()
            assertFalse(vm.state.value.saving)
        }
        assertEquals(listOf(ShareEvent.SAVED, ShareEvent.SAVE_FAILED), events)
    }

    /** The user chose a folder, but the app was restarted meanwhile: the empty document is removed. */
    @Test
    fun savingWithoutAFileStillReachesTheSharer() {
        val vm = viewModel(ready = false)
        sharer.saved = SaveResult.EXPIRED
        vm.save(Uri.EMPTY)
        idle()
        assertNull(sharer.calls.single().second)
    }
}
