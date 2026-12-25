package com.businessdatamanager.baselineprofile

import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.businessdatamanager.core.l10n.R as L10n

/** The app on the device, used by the texts it shows; both apps follow the device's language. */
internal class DrivenApp(private val packageName: String) {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    fun start() {
        device.executeShellCommand("am start -W -n $packageName/com.businessdatamanager.MainActivity")
    }

    /** Accepts everything the first launch asks for; `false` when that was done before. */
    fun passOnboarding(): Boolean {
        val first = checkNotNull(device.wait(Until.findObject(button(ANY_START)), TIMEOUT_MILLIS)) {
            "Neither the onboarding nor the main page appeared"
        }
        if (first.text == text(L10n.string.home_action_new_item)) return false
        tap(L10n.string.onboarding_continue)
        waitFor(By.text(text(L10n.string.onboarding_region_title)))
        tap(L10n.string.onboarding_continue)
        tap(L10n.string.onboarding_adult_yes)
        waitFor(By.text(text(L10n.string.onboarding_terms_title)))
        // Accept needs every document to have been opened.
        listOf(L10n.string.about_legal_terms, L10n.string.about_legal_privacy).forEach { document ->
            tap(document)
            waitFor(By.desc(text(L10n.string.common_back))).click()
            waitFor(By.text(text(L10n.string.onboarding_terms_title)))
        }
        tap(L10n.string.onboarding_terms_accept)
        tap(L10n.string.onboarding_encryption_not_now)
        waitForMainPage()
        return true
    }

    /** The title is the first field of master's form and its only required one. */
    fun addItem(title: String) {
        tap(L10n.string.home_action_new_item)
        waitFor(By.clazz("android.widget.EditText")).text = title
        tap(L10n.string.capture_action_save)
        waitFor(By.text(text(L10n.string.capture_saved)))
        waitFor(By.desc(text(L10n.string.common_action_home))).click()
        waitForMainPage()
    }

    fun waitForMainPage() {
        waitFor(By.text(text(L10n.string.home_action_new_item)))
    }

    fun scrollList() {
        val list = waitFor(By.scrollable(true))
        // Not from the edge, where Android's back gesture starts.
        list.setGestureMargin(device.displayWidth / GESTURE_MARGIN_PART)
        list.fling(Direction.DOWN)
        list.fling(Direction.UP)
        device.waitForIdle()
    }

    fun tap(@StringRes id: Int) = waitFor(By.text(text(id))).click()

    private fun button(texts: List<Int>): BySelector =
        By.text(texts.joinToString("|") { Regex.escape(text(it)) }.toPattern())

    private fun waitFor(selector: BySelector): UiObject2 =
        checkNotNull(device.wait(Until.findObject(selector), TIMEOUT_MILLIS)) { "Not on the screen: $selector" }

    private fun text(@StringRes id: Int): String = instrumentation.context.getString(id)

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val GESTURE_MARGIN_PART = 5
        val ANY_START = listOf(L10n.string.onboarding_continue, L10n.string.home_action_new_item)
    }
}
