package com.businessdatamanager.security

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.SecuritySettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppLockGateTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theUserIsToldThatTheSettingsWereReset() {
        var confirmed = 0
        val state = AppLockState(SecuritySettings(appLock = true, wereReset = true), locked = false)
        compose.setContent {
            AppLockGate(state, onUnlocked = {}, onNoticeShown = {}, onResetConfirmed = { confirmed++ }) { Text("app") }
        }
        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(context.getString(R.string.errors_settings_reset)).assertExists()
        compose.onNodeWithText(context.getString(R.string.common_action_ok)).performClick()
        assertEquals(1, confirmed)
    }
}
