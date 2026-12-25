package com.businessdatamanager.core.export

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LongOperation { EXPORT, BACKUP, RESTORE, CLEANUP }

/** Only one long operation runs at a time (`claude/features/progress-feedback.md`, *Blocking operations*). */
@Singleton
class LongOperations @Inject constructor() {
    private val mutableRunning = MutableStateFlow<LongOperation?>(null)
    val running: StateFlow<LongOperation?> = mutableRunning.asStateFlow()

    /** @return `false` while another operation runs */
    fun start(operation: LongOperation): Boolean = mutableRunning.compareAndSet(null, operation)

    fun end(operation: LongOperation) {
        mutableRunning.compareAndSet(operation, null)
    }
}
