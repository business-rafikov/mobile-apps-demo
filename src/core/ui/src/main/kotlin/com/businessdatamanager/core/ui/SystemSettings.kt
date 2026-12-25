package com.businessdatamanager.core.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Opens a page of the system settings, or their first page on a device without that [page]. */
fun Context.openSystemSettings(page: Intent) {
    try {
        startActivity(page)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
