package com.businessdatamanager.core.data.backup

import com.businessdatamanager.core.model.record.RestoredTimes

/** When something happened. */
internal fun time(name: String) = BackupColumn(name, isRequired = true, number = ::isPossible, isPast = true)

/** A time the user chose, which may be ahead. */
internal fun chosenTime(name: String) = BackupColumn(name, isRequired = false, number = ::isPossible)

/** An impossible time is refused with an [IllegalArgumentException] of its own. */
private fun isPossible(millis: Long): Boolean {
    RestoredTimes.of(millis)
    return true
}
