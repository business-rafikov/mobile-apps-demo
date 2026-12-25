package com.businessdatamanager.whole

import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlin.coroutines.ContinuationInterceptor
import org.junit.rules.ExternalResource

/**
 * Wakes Compose's main-thread dispatcher before each test. The dispatcher lives as long as the JVM, but Robolectric
 * empties the main thread's queue between tests: a wake-up lost there is never sent again, and lists loaded page by
 * page would stay empty in every later test. On a device the queue is never emptied.
 */
internal class AwakeUiDispatcher : ExternalResource() {
    override fun before() {
        val dispatcher = checkNotNull(AndroidUiDispatcher.Main[ContinuationInterceptor])
        // No public way to do this; a renamed field fails every whole-app test here, not somewhere later.
        val wakeUp = dispatcher.javaClass.getDeclaredField("dispatchCallback").apply { isAccessible = true }
        (wakeUp.get(dispatcher) as Runnable).run()
    }
}
