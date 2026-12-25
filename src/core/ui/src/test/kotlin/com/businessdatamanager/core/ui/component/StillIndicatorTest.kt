package com.businessdatamanager.core.ui.component

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Indicators with the system animations turned off (`claude/features/progress-feedback.md`, *Accessibility*). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h240dp-xhdpi")
class StillIndicatorTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun turnAnimationsOff() {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    @Test
    fun theIndicatorStaysWithWordsAndNoPercentage() {
        compose.setContent { BusyIndicator() }
        compose.onNodeWithText("Working…").assertIsDisplayed()
        compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertCountEquals(1)
    }

    @Test
    fun theBarHasNoPercentage() {
        compose.setContent { ProgressPanel("Phase", percent = null) }
        compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertCountEquals(1)
    }

    @Test
    fun light() = capture("light")

    @Test
    fun dark() {
        RuntimeEnvironment.setQualifiers("+night")
        capture("dark")
    }

    private fun capture(name: String) = captureRoboImage("src/test/screenshots/busy_still_$name.png") {
        BusinessDataManagerTheme(darkTheme = isSystemInDarkTheme()) { Surface { Indicators() } }
    }

    @Composable
    private fun Indicators() = Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
        BusyIndicator()
        ProgressPanel("Phase", percent = null)
    }
}
