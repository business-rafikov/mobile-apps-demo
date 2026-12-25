package com.businessdatamanager.feature.locations.position

import com.businessdatamanager.core.data.Coordinates
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A running measurement; [best] is its most accurate reading so far. */
internal data class Measurement(val best: Coordinates? = null)

/**
 * Reads the position for up to [MAX_DURATION] and keeps the most accurate reading (`claude/features/locations.md`,
 * *Coordinates*).
 *
 * @param onDone gets the result once per measurement; `null` = no position was found
 */
internal class PositionReader(
    private val scope: CoroutineScope,
    private val source: PositionSource,
    private val onDone: (Coordinates?) -> Unit
) {
    private val mutableMeasurement = MutableStateFlow<Measurement?>(null)

    /** `null` while nothing is measured. */
    val measurement: StateFlow<Measurement?> = mutableMeasurement.asStateFlow()

    private var job: Job? = null

    fun start(precise: Boolean) {
        if (mutableMeasurement.value != null) return
        mutableMeasurement.value = Measurement()
        job = scope.launch {
            try {
                withTimeoutOrNull(MAX_DURATION) {
                    source.readings(precise).collect { reading ->
                        val best = mutableMeasurement.value?.best
                        if (best == null || reading.accuracyMeters < best.accuracyMeters) {
                            mutableMeasurement.value = Measurement(reading)
                        }
                    }
                }
            } catch (_: SecurityException) {
                // Access was taken away meanwhile: whatever was read so far counts.
            }
            finish()
        }
    }

    /** Ends the measurement early with the best reading so far. */
    fun finish() {
        val result = mutableMeasurement.value ?: return
        mutableMeasurement.value = null
        onDone(result.best)
        job?.cancel()
    }

    companion object {
        val MAX_DURATION = 30.seconds
    }
}
