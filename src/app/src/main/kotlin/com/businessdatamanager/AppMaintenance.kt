package com.businessdatamanager

import android.content.Context
import com.businessdatamanager.core.data.storage.StoredDataCheck
import com.businessdatamanager.feature.settings.DataCleanup
import com.businessdatamanager.feature.settings.storage.StorageForecast
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** What the app does by itself while it is open (`claude/data/data-lifecycle.md`, *Retention*). */
@Singleton
class AppMaintenance @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cleanup: DataCleanup,
    private val check: StoredDataCheck,
    private val forecast: StorageForecast
) {
    // Not tied to a screen: a cleanup that has started finishes also when the user leaves the app.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The app is ready and visible; the databases may be opened. */
    fun onVisible() {
        scope.launch {
            BackgroundCleanup.schedule(context)
            forecast.sample()
            // Damaged data may not show which records exist, so nothing is deleted as belonging to none.
            if (!check.isSuspected) cleanup.runIfDue()
        }
    }
}
