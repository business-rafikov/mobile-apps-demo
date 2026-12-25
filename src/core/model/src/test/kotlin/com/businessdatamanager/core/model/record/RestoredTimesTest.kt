package com.businessdatamanager.core.model.record

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RestoredTimesTest {
    private fun times(now: String) = RestoredTimes(Clock.fixed(Instant.parse(now), ZoneOffset.UTC))

    private fun millis(time: String) = Instant.parse(time).toEpochMilli()

    @Test
    fun whatHappenedIsNeverAhead() {
        val times = times("2026-06-01T00:00:00Z")
        assertEquals(Instant.parse("2026-06-01T00:00:00Z"), times.past(millis("2030-01-01T00:00:00Z")))
        assertEquals(Instant.EPOCH, times.past(0))
    }

    @Test
    fun aClockThatIsEvidentlyWrongLimitsNothing() {
        val later = Instant.parse("2026-06-01T00:00:00Z")
        assertEquals(later, times("1970-01-02T00:00:00Z").past(later.toEpochMilli()))
    }

    @Test
    fun impossibleTimesAreRefused() {
        listOf(Long.MIN_VALUE, Long.MAX_VALUE, millis("1700-01-01T00:00:00Z"), millis("2300-01-01T00:00:00Z")).forEach {
            assertThrows(IllegalArgumentException::class.java) { RestoredTimes.of(it) }
        }
        RestoredTimes.of(millis("2100-12-31T23:59:59Z"))
    }
}
