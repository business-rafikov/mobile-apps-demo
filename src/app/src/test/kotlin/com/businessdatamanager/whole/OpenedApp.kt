package com.businessdatamanager.whole

import android.os.Bundle
import androidx.annotation.StringRes
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import com.businessdatamanager.MainActivity
import com.businessdatamanager.core.forms.AUTOSAVE_DELAY_MS
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.ui.section.newItemName
import java.util.concurrent.TimeUnit
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowLooper

/** The running app of a whole-app test (claude/dev/testing.md, *Whole-app tests*), used by what its screens show. */
internal class OpenedApp(private val compose: ComposeTestRule, private val domain: () -> DomainConfig) {
    private var controller: ActivityController<MainActivity>? = null

    val activity: MainActivity get() = checkNotNull(controller).get()

    fun open() {
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    /**
     * Android ends the process in the background and starts the app again later: only the saved state and the stored
     * files are left of the screens and their view models. The app's singletons live on, unlike on a device.
     */
    fun endProcessAndReopen() {
        val state = Bundle()
        checkNotNull(controller).pause().stop().saveInstanceState(state).destroy()
        controller = Robolectric.buildActivity(MainActivity::class.java).setup(state)
    }

    fun close() {
        controller?.close()
        controller = null
    }

    fun back() = compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }

    /** Waits for the element, because the app reads its data in the background. */
    fun waitFor(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        waitUntil { exists(matcher) }
        return compose.onNode(matcher)
    }

    fun waitUntilGone(matcher: SemanticsMatcher) = waitUntil { !exists(matcher) }

    fun waitUntil(condition: () -> Boolean) {
        try {
            compose.waitUntil(TIMEOUT_MILLIS, condition)
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Not reached; the app shows:\n${screen()}", e)
        }
    }

    private fun screen(): String = compose.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE)

    private fun exists(matcher: SemanticsMatcher) =
        compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    fun waitForText(@StringRes text: Int) = waitFor(hasText(string(text)))

    /** Taps the button with this text, scrolling to it when the page is longer than the screen. */
    fun tap(@StringRes text: Int) = tap(string(text))

    fun tap(text: String) {
        val button = waitFor(hasText(text) and hasClickAction() and !hasSetTextAction())
        // Dialogs and bars do not scroll.
        runCatching { button.performScrollTo() }
        button.performClick()
    }

    fun tapIcon(@StringRes description: Int) {
        waitFor(hasContentDescription(string(description)) and hasClickAction()).performClick()
    }

    fun type(label: String, text: String) {
        waitFor(hasText(label) and hasSetTextAction()).performScrollTo().performTextInput(text)
    }

    /** Lets the quiet time pass after which a form keeps its entries as a draft. */
    fun passAutosaveTime() {
        compose.waitForIdle()
        compose.runOnUiThread { ShadowLooper.idleMainLooper(AUTOSAVE_DELAY_MS, TimeUnit.MILLISECONDS) }
    }

    /** The main page is the only one with the New item button. */
    fun waitForMainPage() = waitFor(hasText(string(domain().newItemName())) and hasClickAction())

    companion object {
        /** Generous for a busy computer; a passing test never waits this long. */
        private const val TIMEOUT_MILLIS = 10_000L

        fun string(@StringRes id: Int, vararg arguments: Any): String =
            RuntimeEnvironment.getApplication().getString(id, *arguments)
    }
}
