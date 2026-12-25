package com.businessdatamanager.review

import android.app.Activity
import android.app.Application
import com.businessdatamanager.core.diagnostics.Diagnostics
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** When the review card is requested, and that nothing of a missing Google Play reaches the app. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ReviewPromptTest {
    private val events = mutableListOf<String>()
    private val diagnostics = object : Diagnostics {
        override fun report(error: Throwable, code: String, contextTag: String) {
            events += code
        }

        override fun event(code: String) {
            events += code
        }
    }
    private val activity = Robolectric.buildActivity(Activity::class.java).get()
    private var requests = 0
    private var shown = 0

    private fun prompt(
        accepted: Instant? = NOW - Duration.ofDays(30),
        source: ReviewCardSource = ReviewCardSource { ReviewCard { shown++ } }
    ) = ReviewPrompt(
        source = {
            requests++
            source.request()
        },
        firstAcceptance = { accepted },
        clock = Clock.fixed(NOW, ZoneOffset.UTC),
        diagnostics = diagnostics,
        timeout = 50.milliseconds
    )

    private fun ReviewPrompt.saved(isStillThere: Boolean = true) =
        runBlocking { onRecordSaved(activity) { isStillThere } }

    @Test
    fun theCardIsRequestedOncePerRun() {
        val prompt = prompt()
        repeat(3) { prompt.saved() }
        assertEquals(1 to 1, requests to shown)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun nothingIsRequestedInTheFirst30DaysOrBeforeAnyAcceptance() {
        prompt(accepted = NOW - Duration.ofDays(30) + Duration.ofSeconds(1)).saved()
        prompt(accepted = null).saved()
        assertEquals(0, requests)
    }

    @Test
    fun theCardNeverCoversAnotherScreen() {
        prompt().saved(isStillThere = false)
        assertEquals("elsewhere from the start", 0 to 0, requests to shown)
        val answers = ArrayDeque(listOf(true, false))
        runBlocking { prompt().onRecordSaved(activity) { answers.removeFirst() } }
        assertEquals("left while Google Play answered", 1 to 0, requests to shown)
    }

    @Test
    fun failuresOfGooglePlayAreSkippedSilently() {
        val errors = listOf(
            IllegalStateException("missing"),
            SecurityException("disabled"),
            NoClassDefFoundError("outdated")
        )
        val failing = errors.map { ReviewCardSource { throw it } } + listOf(
            ReviewCardSource { awaitCancellation() },
            ReviewCardSource { ReviewCard { error("not shown") } }
        )
        failing.forEach { prompt(source = it).saved() }
        assertEquals(List(failing.size) { ReviewPrompt.EVENT_UNAVAILABLE }, events)
    }

    @Test
    fun theRealLibraryOnADeviceWithoutGooglePlayIsSkippedToo() {
        prompt(source = PlayReviewCardSource(RuntimeEnvironment.getApplication())).saved()
        assertEquals(0, shown)
        assertEquals(listOf(ReviewPrompt.EVENT_UNAVAILABLE), events)
    }

    private companion object {
        val NOW: Instant = Instant.parse("2027-03-01T12:00:00Z")
    }
}
