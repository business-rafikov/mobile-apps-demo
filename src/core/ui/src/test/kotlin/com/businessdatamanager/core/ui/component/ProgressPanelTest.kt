package com.businessdatamanager.core.ui.component

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class ProgressPanelTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun cancellingAsksFirst() {
        var cancelled = 0
        compose.setContent { ProgressPanel("Phase", percent = 10, onCancel = { cancelled++ }) }

        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Keep going").performClick()
        assertEquals(0, cancelled)

        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Stop").performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun theControlIsDisabledDuringTheCleanup() {
        compose.setContent { ProgressPanel("Phase", percent = 10, onCancel = {}, cancelling = true) }
        compose.onNodeWithText("Cancelling…").assertExists()
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
    }

    @Test
    fun light() = capture("light")

    @Test
    fun dark() = capture("dark", night = true)

    @Test
    fun rtlLargestFont() = capture("rtl_font_2x", rtl = true, fontScale = 2f)

    private fun capture(name: String, night: Boolean = false, rtl: Boolean = false, fontScale: Float = 1f) {
        if (night) RuntimeEnvironment.setQualifiers("+night")
        RuntimeEnvironment.setFontScale(fontScale)
        captureRoboImage("src/test/screenshots/progress_panel_$name.png") {
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                BusinessDataManagerTheme(darkTheme = isSystemInDarkTheme()) { Surface { Panel() } }
            }
        }
    }

    @Composable
    private fun Panel() = ProgressPanel("Phase", percent = 42, count = ProgressCount(1_260, 3_000), onCancel = {})
}
