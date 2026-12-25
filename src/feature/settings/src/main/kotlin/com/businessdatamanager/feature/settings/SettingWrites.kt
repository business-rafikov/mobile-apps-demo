package com.businessdatamanager.feature.settings

import androidx.annotation.StringRes
import com.businessdatamanager.core.data.isStorageFull
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.l10n.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Stores settings; a failure is recorded, and [messages] tells the user (`claude/main/robustness.md`). */
internal class SettingWrites(private val diagnostics: Diagnostics) {
    private val channel = Channel<Int>(Channel.CONFLATED)

    /** String resources, each shown once. */
    val messages: Flow<Int> = channel.receiveAsFlow()

    /** @return `false` when [write] failed */
    suspend fun run(write: suspend () -> Unit): Boolean {
        val error = diagnostics.attempt(ERROR_SAVE, CONTEXT, write) ?: return true
        channel.send(error.message())
        return false
    }

    @StringRes
    private fun Exception.message(): Int =
        if (isStorageFull()) R.string.errors_storage_full else R.string.errors_save_failed

    private companion object {
        const val ERROR_SAVE = "settings.save_failed"
        const val CONTEXT = "settings"
    }
}
