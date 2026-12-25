package com.businessdatamanager.core.model.progress

import java.math.BigInteger
import java.math.RoundingMode

/**
 * The progress a long operation publishes (`claude/features/progress-feedback.md`, *Progress bar*). Domain-neutral:
 * each feature defines its own phases as [P]. Contains only phases and numbers, never file names or record content.
 *
 * @property unitsDone units of work done, weighted by cost (records by count, photos and audio clips by bytes)
 * @property unitsTotal all units of work; `null` while they are still being counted (indeterminate bar)
 * @property canCancel whether cancelling is still possible (`claude/features/progress-feedback.md`, *Cancelling*)
 */
data class OperationProgress<out P>(val phase: P, val unitsDone: Long, val unitsTotal: Long?, val canCancel: Boolean) {
    init {
        require(unitsDone >= 0) { "unitsDone must not be negative" }
        require(unitsTotal == null || unitsTotal >= 0) { "unitsTotal must not be negative" }
    }

    /** Whole percent, rounded down, so 100 appears only when all units are done; `null` while counting. */
    val percent: Int?
        get() = unitsTotal?.let { total ->
            if (total == 0L) {
                FULL
            } else {
                (big(unitsDone.coerceAtMost(total)) * big(FULL) / big(total)).toInt()
            }
        }

    /**
     * The progress to publish after [previous], so the bar never moves backwards: a smaller done share than before
     * (e.g., because the total grew) is raised to the previous share (`claude/features/progress-feedback.md`,
     * *Calculation*).
     */
    fun notBehind(previous: OperationProgress<@UnsafeVariance P>?): OperationProgress<P> {
        val total = unitsTotal
        val previousTotal = previous?.unitsTotal
        val comparable = total != null && total > 0 && previousTotal != null && previousTotal > 0
        // done / total < previousDone / previousTotal, compared without division or overflow.
        return if (comparable && big(unitsDone) * big(previousTotal) < big(previous.unitsDone) * big(total)) {
            val raised = (big(previous.unitsDone) * big(total)).toBigDecimal()
                .divide(big(previousTotal).toBigDecimal(), 0, RoundingMode.CEILING)
                .toLong()
            copy(unitsDone = raised.coerceAtMost(total))
        } else {
            this
        }
    }

    private companion object {
        const val FULL = 100

        fun big(value: Long): BigInteger = BigInteger.valueOf(value)

        fun big(value: Int): BigInteger = BigInteger.valueOf(value.toLong())
    }
}
