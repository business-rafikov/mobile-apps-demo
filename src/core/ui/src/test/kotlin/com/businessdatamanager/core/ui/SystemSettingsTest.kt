package com.businessdatamanager.core.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SystemSettingsTest {
    @Test
    fun aMissingPageOpensTheFirstPage() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).checkActivities(true)
        val settings = ComponentName("com.example.settings", "com.example.settings.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(settings)
            addIntentFilterForActivity(
                settings,
                IntentFilter(Settings.ACTION_SETTINGS).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            )
        }
        Robolectric.buildActivity(Activity::class.java).get()
            .openSystemSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        assertEquals(Settings.ACTION_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }
}
