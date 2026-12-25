package com.businessdatamanager.recovery

import android.app.Application
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.recovery.RecoveryStatus
import com.businessdatamanager.core.l10n.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Nothing is deleted without both confirmations (claude/features/storage-encryption.md, *Encrypted-data cleanup*). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class KeyRecoveryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val cleanUps = mutableListOf<Boolean>()
    private var retries = 0

    private fun show(
        isStorageEncrypted: Boolean = true,
        phase: RecoveryPhase = RecoveryPhase.IDLE,
        keys: KeyState = KeyState.INVALIDATED
    ) = compose.setContent {
        KeyRecoveryScreen(
            status = RecoveryStatus(keys, isStorageEncrypted),
            phase = phase,
            onCleanUp = { cleanUps += it },
            onRetry = { retries++ },
            onCloseApp = {}
        )
    }

    private fun node(text: Int) = compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(text))

    private fun click(text: Int) = node(text).performScrollTo().performClick()

    @Test
    fun bothButtonsNeedTheCheckboxAndTheSecondConfirmation() {
        show()
        node(R.string.security_recovery_delete).assertIsNotEnabled()
        node(R.string.security_recovery_restore).assertIsNotEnabled()

        click(R.string.security_recovery_confirm_checkbox)
        click(R.string.security_recovery_restore)
        node(R.string.security_recovery_dialog_cancel).performClick()
        assertEquals(emptyList<Boolean>(), cleanUps)

        click(R.string.security_recovery_restore)
        node(R.string.security_recovery_dialog_confirm).performClick()
        click(R.string.security_recovery_delete)
        node(R.string.security_recovery_dialog_confirm).performClick()
        assertEquals("restores only when asked", listOf(true, false), cleanUps)
    }

    @Test
    fun nothingCanBeStartedOrClosedWhileDeleting() {
        // The spinner never ends, so the clock must not wait for it.
        compose.mainClock.autoAdvance = false
        show(phase = RecoveryPhase.CLEANING_UP)
        compose.mainClock.advanceTimeByFrame()
        node(R.string.security_recovery_progress).assertExists()
        node(R.string.security_recovery_confirm_checkbox).assertIsNotEnabled()
        node(R.string.security_recovery_delete).assertIsNotEnabled()
        node(R.string.security_recovery_close_app).assertIsNotEnabled()
    }

    @Test
    fun withoutDeletedRecordsNoRestoreIsOffered() {
        show(isStorageEncrypted = false)
        node(R.string.security_recovery_restore).assertDoesNotExist()
    }

    @Test
    fun onlyKeysThatMayStillWorkCanBeTriedAgain() {
        show(keys = KeyState.UNAVAILABLE)
        click(R.string.common_action_retry)
        assertEquals(1, retries)
        assertEquals(emptyList<Boolean>(), cleanUps)
    }

    @Test
    fun lostKeysAreNotTriedAgain() {
        show()
        node(R.string.common_action_retry).assertDoesNotExist()
    }
}
