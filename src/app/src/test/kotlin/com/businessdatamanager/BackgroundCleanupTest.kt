package com.businessdatamanager

import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobScheduler
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The cleanup while the app stays closed (claude/data/data-lifecycle.md, *Retention*). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackgroundCleanupTest {
    private val runs = mutableListOf<Duration>()
    private var sweeps = 0

    private fun run(mayOpenData: suspend () -> Boolean) =
        runBlocking { BackgroundCleanup({ sweeps++ }, mayOpenData) { runs += it }.run() }

    @Test
    fun nothingIsOpenedWhileTheAppStartHasWorkToDo() {
        run { false }
        run { throw IOException() }
        assertEquals(emptyList<Duration>(), runs)
        run { true }
        assertEquals(listOf(Duration.ofDays(1)), runs)
        assertEquals("temporary files are always swept", 3, sweeps)
    }

    @Test
    fun theJobIsScheduledOnceWithoutConditionsOrPersistence() {
        val context = RuntimeEnvironment.getApplication()
        val scheduler = context.getSystemService(JobScheduler::class.java)
        BackgroundCleanup.schedule(context)
        val job = scheduler.allPendingJobs.single()
        BackgroundCleanup.schedule(context)
        assertEquals("not scheduled again", listOf(job), scheduler.allPendingJobs)
        assertEquals(CleanupJobService::class.java.name, job.service.className)
        assertEquals(Duration.ofHours(12).toMillis(), job.intervalMillis)
        assertFalse(job.isPersisted)
        assertEquals(JobInfo.NETWORK_TYPE_NONE, job.networkType)
    }
}
