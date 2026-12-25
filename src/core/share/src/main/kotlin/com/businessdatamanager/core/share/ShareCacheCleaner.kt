package com.businessdatamanager.core.share

import android.app.Activity
import android.app.Application
import android.os.Bundle
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Cleans the share cache when the user opens the app (`claude/features/sharing.md`, *Temp-file cleanup*). Android also
 * starts the process without a screen, to let a receiving app read its file; nothing is deleted then.
 */
class ShareCacheCleaner internal constructor(private val cache: ShareCache, private val scope: CoroutineScope) :
    Application.ActivityLifecycleCallbacks {
    @Inject
    constructor(cache: ShareCache) : this(cache, CoroutineScope(Dispatchers.IO))

    private var isColdStart = true
    private var isRestored = false
    private var started = 0

    override fun onActivityStarted(activity: Activity) {
        started++
        if (started > 1) return
        val isFirst = isColdStart
        isColdStart = false
        scope.launch { if (isFirst) cache.clear(isRestored) else cache.sweep() }
    }

    override fun onActivityStopped(activity: Activity) {
        started--
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (isColdStart) isRestored = savedInstanceState != null
    }

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
