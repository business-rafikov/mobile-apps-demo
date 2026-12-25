package com.businessdatamanager.review

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewManagerFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** The only code that touches Google Play's library (`claude/features/app-review.md`). */
internal class PlayReviewCardSource @Inject constructor(@param:ApplicationContext private val context: Context) :
    ReviewCardSource {
    override suspend fun request(): ReviewCard {
        val manager = ReviewManagerFactory.create(context)
        val info = manager.requestReviewFlow().result()
        return ReviewCard { activity -> manager.launchReviewFlow(activity, info).result() }
    }
}

/** Waits for the task; its failure is thrown. */
private suspend fun <T> Task<T>.result(): T = suspendCancellableCoroutine { waiting ->
    addOnCompleteListener { task ->
        val failure = task.exception
        when {
            // Not a CancellationException, which would end the caller instead of being skipped.
            task.isCanceled -> waiting.resumeWithException(IllegalStateException("Cancelled by Google Play"))

            failure != null -> waiting.resumeWithException(failure)

            else -> waiting.resume(task.result)
        }
    }
}
