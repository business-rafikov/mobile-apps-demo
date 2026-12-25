package com.businessdatamanager

import android.app.Application
import com.businessdatamanager.core.data.storage.StoredDataCheck
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.LocalDiagnostics
import com.businessdatamanager.core.share.ShareCacheCleaner
import com.businessdatamanager.security.AppLock
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class BusinessDataApplication : Application() {
    @Inject
    lateinit var diagnostics: LocalDiagnostics

    @Inject
    lateinit var storedDataCheck: StoredDataCheck

    @Inject
    lateinit var shareCacheCleaner: ShareCacheCleaner

    @Inject
    lateinit var appLock: AppLock

    override fun onCreate() {
        super.onCreate()
        diagnostics.installCrashHandler()
        storedDataCheck.installCrashHandler()
        diagnostics.event(Diagnostics.EVENT_APP_START)
        registerActivityLifecycleCallbacks(shareCacheCleaner)
        registerActivityLifecycleCallbacks(appLock)
    }
}
