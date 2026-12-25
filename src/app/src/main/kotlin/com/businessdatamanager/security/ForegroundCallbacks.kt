package com.businessdatamanager.security

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** The callbacks for whoever only needs to know when an activity becomes visible and when it no longer is. */
interface ForegroundCallbacks : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
