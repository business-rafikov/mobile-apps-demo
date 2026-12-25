package com.businessdatamanager.core.share

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ShareCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private val captures by lazy { folder.root.resolve("tmp").apply { mkdirs() } }
    private val cache by lazy { ShareCache(folder.root.resolve("export"), captures, Clock.fixed(now, ZoneOffset.UTC)) }

    private fun file(name: String, ageMinutes: Long) = cache.file(name).apply {
        writeText("data")
        setLastModified(now.minusSeconds(ageMinutes * 60).toEpochMilli())
    }

    @Test
    fun theSweepKeepsFilesOfTheLastHour() {
        file("old", ageMinutes = 61)
        file("new", ageMinutes = 59)
        cache.sweep()
        assertEquals(listOf("new"), folder.root.resolve("export").list()?.toList())
    }

    @Test
    fun clearingDeletesEveryFile() {
        file("new", ageMinutes = 0)
        cache.clear(isRestored = false)
        assertTrue(folder.root.resolve("export").list().isNullOrEmpty())
    }

    private fun capture(name: String, ageHours: Long) = captures.resolve(name).apply {
        writeText("data")
        setLastModified(now.minusSeconds(ageHours * 3600).toEpochMilli())
    }

    @Test
    fun inTheBackgroundOnlyOldCapturesAreDeleted() {
        file("export", ageMinutes = 61)
        capture("old", ageHours = 25)
        capture("camera", ageHours = 23)
        cache.sweep()
        assertEquals(2, captures.list()?.size)
        cache.sweepInBackground()
        assertEquals(listOf("camera"), captures.list()?.toList())
        assertTrue(folder.root.resolve("export").list().isNullOrEmpty())
    }
}
