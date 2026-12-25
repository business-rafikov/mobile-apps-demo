package com.businessdatamanager.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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

/** Short texts stay side by side, long ones wrap (`claude/features/capture.md`, *Item form*). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h240dp-xhdpi")
class SingleChoiceButtonsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aLongChoiceCanBeSelected() {
        var chosen: Int? = null
        compose.setContent { SingleChoiceButtons(LONG, selected = 0, enabled = true) { chosen = it } }
        compose.onNodeWithText("Not answered by the customer").performClick()
        assertEquals(2, chosen)
    }

    @Test
    fun light() = capture("light")

    @Test
    fun largestFont() {
        RuntimeEnvironment.setFontScale(2f)
        capture("font_2x")
    }

    private fun capture(name: String) = captureRoboImage("src/test/screenshots/choice_buttons_$name.png") {
        BusinessDataManagerTheme(darkTheme = false) { Surface { Both() } }
    }

    @Composable
    private fun Both() = Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
        SingleChoiceButtons(SHORT, selected = 1, enabled = true) {}
        SingleChoiceButtons(LONG, selected = 1, enabled = true) {}
    }

    private companion object {
        val SHORT = listOf(0 to "Yes", 1 to "No", 2 to "Not set")
        val LONG = listOf(0 to "Certainly", 1 to "Under no circumstances", 2 to "Not answered by the customer")
    }
}
