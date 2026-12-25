package com.businessdatamanager.core.ui.component

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Delay, minimum display time and double-activation guard (`claude/features/progress-feedback.md`). */
@RunWith(RobolectricTestRunner::class)
class BusyIndicatorTest {
    @get:Rule
    val compose = createComposeRule()

    private var busyState by mutableStateOf(false)
    private var visible = false

    /** Writes the state and lets Compose see it, as a ViewModel update would. */
    private var busy: Boolean
        get() = busyState
        set(value) {
            busyState = value
            Snapshot.sendApplyNotifications()
        }

    private fun showVisibility() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            visible = rememberBusyIndicatorVisible(busyState)
            Text(if (visible) "shown" else "hidden")
        }
        compose.mainClock.advanceTimeByFrame()
    }

    @Test
    fun fastActionsNeverShowTheIndicator() {
        showVisibility()
        busy = true
        compose.mainClock.advanceTimeBy(200)
        busy = false
        compose.mainClock.advanceTimeBy(1_000)

        assertEquals(false, visible)
    }

    @Test
    fun indicatorAppearsAfterTheDelay() {
        showVisibility()
        busy = true
        compose.mainClock.advanceTimeBy(BusyTiming.SHOW_DELAY_MS - 50)
        assertEquals(false, visible)

        compose.mainClock.advanceTimeBy(100)
        assertEquals(true, visible)
    }

    @Test
    fun indicatorStaysForTheMinimumTime() {
        showVisibility()
        busy = true
        compose.mainClock.advanceTimeBy(BusyTiming.SHOW_DELAY_MS + 50)
        busy = false
        compose.mainClock.advanceTimeBy(BusyTiming.MIN_VISIBLE_MS - 150)
        assertEquals(true, visible)

        compose.mainClock.advanceTimeBy(300)
        assertEquals(false, visible)
    }

    @Test
    fun busyButtonIsDisabledAtOnce() {
        var clicks by mutableStateOf(0)
        compose.setContent { BusyButton(text = "Save", busy = clicks > 0, onClick = { clicks++ }) }

        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Save").performClick()

        assertEquals(1, clicks)
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun busyButtonDescribesItsIndicator() {
        compose.mainClock.autoAdvance = false
        compose.setContent { BusyButton(text = "Save", busy = true, onClick = {}) }
        compose.mainClock.advanceTimeBy(BusyTiming.SHOW_DELAY_MS + 100)

        compose.onNodeWithContentDescription("Working\u2026").assertExists()
    }
}
