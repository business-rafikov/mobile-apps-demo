package com.businessdatamanager.core.model.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OperationProgressTest {
    @Test
    fun percentIsUnknownWhileCounting() {
        assertNull(OperationProgress(Phase.PREPARING, unitsDone = 0, unitsTotal = null, canCancel = true).percent)
    }

    @Test
    fun percentIsRoundedDown() {
        assertEquals(99, OperationProgress(Phase.WRITING, 999, 1000, canCancel = true).percent)
    }

    @Test
    fun percentNeverExceedsHundred() {
        assertEquals(100, OperationProgress(Phase.WRITING, 120, 100, canCancel = true).percent)
    }

    @Test
    fun emptyWorkIsComplete() {
        assertEquals(100, OperationProgress(Phase.WRITING, 0, 0, canCancel = false).percent)
    }

    @Test
    fun negativeUnitsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            OperationProgress(Phase.WRITING, -1, 100, canCancel = true)
        }
    }

    @Test
    fun progressNeverMovesBackwards() {
        val previous = OperationProgress(Phase.WRITING, 50, 100, canCancel = true)
        // The total grew (e.g., more photos found), which would make the bar jump back.
        val next = OperationProgress(Phase.WRITING, 60, 200, canCancel = true).notBehind(previous)

        assertEquals(50, next.percent)
        assertEquals(100L, next.unitsDone)
    }

    @Test
    fun largeByteCountsDoNotOverflow() {
        val previous = OperationProgress(Phase.WRITING, Long.MAX_VALUE / 2, Long.MAX_VALUE, canCancel = true)
        val next = OperationProgress(Phase.WRITING, 1, Long.MAX_VALUE, canCancel = true).notBehind(previous)

        assertEquals(49, next.percent)
    }

    @Test
    fun forwardProgressIsKept() {
        val previous = OperationProgress(Phase.WRITING, 50, 100, canCancel = true)
        val next = OperationProgress(Phase.VERIFYING, 70, 100, canCancel = false)

        assertEquals(next, next.notBehind(previous))
    }

    private enum class Phase { PREPARING, WRITING, VERIFYING }
}
