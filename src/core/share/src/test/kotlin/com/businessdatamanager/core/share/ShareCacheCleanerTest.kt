package com.businessdatamanager.core.share

import android.app.Activity
import android.os.Bundle
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareCacheCleanerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = Instant.parse("2026-12-24T12:00:00Z")

    @Test
    fun theFirstStartClearsEverythingAndLaterOnesOnlyOldFiles() {
        val cache = ShareCache(folder.root.resolve("export"), folder.newFolder("tmp"), Clock.fixed(now, ZoneOffset.UTC))
        val cleaner = ShareCacheCleaner(cache, CoroutineScope(Dispatchers.Unconfined))
        val activity = Activity()
        fun file(name: String, ageMinutes: Long) = cache.file(name).apply {
            writeText("data")
            setLastModified(now.minusSeconds(ageMinutes * 60).toEpochMilli())
        }
        fun names() = folder.root.resolve("export").list().orEmpty().toList()

        file("before", ageMinutes = 1)
        cleaner.onActivityStarted(activity)
        assertEquals(emptyList<String>(), names())

        file("new", ageMinutes = 1)
        file("old", ageMinutes = 61)
        cleaner.onActivityStopped(activity)
        cleaner.onActivityStarted(activity)
        assertEquals(listOf("new"), names())
    }

    @Test
    fun aPictureTheCameraStillReturnsIsKept() {
        val captures = folder.newFolder("tmp")
        val cache = ShareCache(folder.root.resolve("export"), captures, Clock.fixed(now, ZoneOffset.UTC))
        fun start(state: Bundle?) = ShareCacheCleaner(cache, CoroutineScope(Dispatchers.Unconfined)).run {
            onActivityCreated(Activity(), state)
            onActivityStarted(Activity())
        }
        captures.resolve("picture").writeText("data")

        start(Bundle())
        assertEquals(1, captures.list()?.size)
        start(null)
        assertEquals(0, captures.list()?.size)
    }
}
