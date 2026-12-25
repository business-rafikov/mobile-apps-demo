package com.businessdatamanager.core.settings

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** How full the storage was on [date]. Sizes in bytes only, never names or paths (claude/main/robustness.md). */
data class StorageSample(val date: LocalDate, val appBytes: Long, val totalBytes: Long, val freeBytes: Long)

/**
 * What the low-storage forecast is based on (`claude/main/robustness.md`, *Low-storage forecast alert*).
 *
 * @property samples at most one per day, oldest first
 * @property lastCheck the day of the last forecast; `null` = never
 */
data class StorageHistory(val samples: List<StorageSample> = emptyList(), val lastCheck: LocalDate? = null)

interface StorageHistoryRepository {
    val storageHistory: Flow<StorageHistory>

    suspend fun update(transform: (StorageHistory) -> StorageHistory)
}
