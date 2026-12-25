package com.businessdatamanager.review

import android.app.Activity
import com.businessdatamanager.core.data.TermsAcceptanceStore
import com.businessdatamanager.core.diagnostics.Diagnostics
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** Google Play's review card, ready to be shown. */
internal fun interface ReviewCard {
    suspend fun show(activity: Activity)
}

/** Where the review card comes from; every call may fail in any way or never answer. */
internal fun interface ReviewCardSource {
    suspend fun request(): ReviewCard
}

/**
 * Requests Google Play's review card (`claude/features/app-review.md`): at most once per app run and not in the first
 * [WAIT] after the first acceptance of the legal documents. Google Play alone decides whether the card appears and
 * never tells. Without a working Google Play the request is skipped silently (`claude/main/robustness.md`, *Missing
 * Google Play*).
 */
@Singleton
internal class ReviewPrompt(
    private val source: ReviewCardSource,
    private val firstAcceptance: suspend () -> Instant?,
    private val clock: Clock,
    private val diagnostics: Diagnostics,
    private val timeout: Duration = TIMEOUT
) {
    @Inject
    constructor(source: PlayReviewCardSource, terms: TermsAcceptanceStore, diagnostics: Diagnostics) : this(
        source = source,
        // The newest acceptance comes first.
        firstAcceptance = { terms.history().lastOrNull()?.acceptedAt },
        clock = Clock.systemUTC(),
        diagnostics = diagnostics
    )

    private var wasRequested = false

    /**
     * The user is back in the records list after saving a record. Called on the main thread.
     *
     * @param isStillThere whether the user is in the list, asked again once Google Play has answered: the card never
     *   covers another screen
     */
    suspend fun onRecordSaved(activity: Activity, isStillThere: () -> Boolean) = skippingFailures {
        if (!isStillThere()) return@skippingFailures
        val start = firstAcceptance()?.plus(WAIT.toJavaDuration())
        if (start == null || clock.instant() < start || wasRequested) return@skippingFailures
        wasRequested = true
        val card = withTimeout(timeout) { source.request() }
        if (isStillThere()) card.show(activity)
    }

    // Google's library may throw anything, also errors of missing classes.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun skippingFailures(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            diagnostics.event(EVENT_UNAVAILABLE)
        } catch (_: LinkageError) {
            diagnostics.event(EVENT_UNAVAILABLE)
        }
    }

    companion object {
        const val EVENT_UNAVAILABLE = "play.unavailable"
        val WAIT = 30.days
        private val TIMEOUT = 10.seconds
    }
}
