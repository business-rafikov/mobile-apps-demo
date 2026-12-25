package com.businessdatamanager.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

/**
 * The stored settings; `null` while the file cannot be read, which is tried again until it works. Whoever protects
 * data with them must not take `null` for "off" (`claude/features/settings.md`, *Unreadable settings*).
 */
internal fun DataStore<Preferences>.preferencesOrNull(): Flow<Preferences?> = data
    .map<Preferences, Preferences?> { it }
    .retryWhen { error, _ ->
        if (error !is IOException) return@retryWhen false
        emit(null)
        delay(RETRY_AFTER)
        true
    }

/** A damaged file never becomes readable again: the defaults replace it, but with App lock on. */
internal val damagedSettings = ReplaceFileCorruptionHandler {
    preferencesOf(SettingsKeys.APP_LOCK to true, SettingsKeys.WAS_RESET to true)
}

private val RETRY_AFTER = 5.seconds
