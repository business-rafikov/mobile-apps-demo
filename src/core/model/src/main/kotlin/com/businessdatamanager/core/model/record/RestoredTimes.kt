package com.businessdatamanager.core.model.record

import java.time.Clock
import java.time.Instant

/**
 * The limits for the times of a backup, which can be made or changed outside the app
 * (`claude/data/data-lifecycle.md`, *Backup & restore*).
 *
 * @param clock of the device that restores
 */
class RestoredTimes(clock: Clock) {
    /** `null` while the clock of the device is evidently wrong and cannot limit anything. */
    private val now: Instant? = clock.instant().takeIf { it >= CLOCK_IS_WRONG_BEFORE }

    /**
     * When something happened: a time after now comes from a wrong clock or a changed backup and counts as now, so that
     * the row does not win against every later change.
     */
    fun past(epochMillis: Long): Instant = of(epochMillis).let { if (now != null && it > now) now else it }

    companion object {
        private val EARLIEST = Instant.parse("1800-01-01T00:00:00Z")
        private val LATEST = Instant.parse("2200-01-01T00:00:00Z")
        private val CLOCK_IS_WRONG_BEFORE = Instant.parse("2026-01-01T00:00:00Z")

        /** @throws IllegalArgumentException when no clock or date picker can have made the time */
        fun of(epochMillis: Long): Instant = Instant.ofEpochMilli(epochMillis).also {
            require(it in EARLIEST..LATEST) { "Impossible time in backup" }
        }
    }
}
