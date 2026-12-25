package com.businessdatamanager

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.businessdatamanager.core.data.recovery.EncryptedDataRecovery
import com.businessdatamanager.core.data.storage.StorageEncryptionMigration
import com.businessdatamanager.core.data.storage.StoredDataCheck
import com.businessdatamanager.core.share.ShareCache
import com.businessdatamanager.feature.settings.DataCleanup
import com.businessdatamanager.feature.settings.storage.StorageForecast
import com.businessdatamanager.recovery.DataWipe
import dagger.hilt.android.AndroidEntryPoint
import java.io.IOException
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The cleanup while the app stays closed (`claude/data/data-lifecycle.md`, *Retention*). */
class BackgroundCleanup internal constructor(
    private val sweepTemporaryFiles: () -> Unit,
    private val mayOpenData: suspend () -> Boolean,
    private val cleanUp: suspend (ahead: Duration) -> Unit
) {
    @Inject
    constructor(
        wipe: DataWipe,
        migration: StorageEncryptionMigration,
        recovery: EncryptedDataRecovery,
        check: StoredDataCheck,
        cleanup: DataCleanup,
        forecast: StorageForecast,
        shares: ShareCache
    ) : this(
        sweepTemporaryFiles = shares::sweepInBackground,
        mayOpenData = {
            !wipe.isRequested() && !migration.isPending() && !check.isSuspected && !recovery.check().isNeeded
        },
        cleanUp = { ahead ->
            forecast.sample()
            cleanup.runIfDue(ahead)
        }
    )

    /**
     * Only the temporary files are swept while the next app start has to work on the stored files before anything opens
     * them.
     */
    suspend fun run() {
        sweepTemporaryFiles()
        val mayOpen = try {
            mayOpenData()
        } catch (_: IOException) {
            // The app start checks again and reports it.
            false
        }
        if (mayOpen) cleanUp(LONGEST_GAP)
    }

    companion object {
        private const val JOB_ID = 1
        private val PERIOD: Duration = Duration.ofHours(12)

        /** The system runs a periodic job at any time within each period, so two runs can be two periods apart. */
        internal val LONGEST_GAP: Duration = PERIOD.multipliedBy(2)

        /** Keeps a job that is already scheduled, because scheduling it again would restart its period. */
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.allPendingJobs.any { it.id == JOB_ID && it.intervalMillis == PERIOD.toMillis() }) return
            val service = ComponentName(context, CleanupJobService::class.java)
            scheduler.schedule(JobInfo.Builder(JOB_ID, service).setPeriodic(PERIOD.toMillis()).build())
        }
    }
}

/** Started only by the system, for the job of [BackgroundCleanup.schedule]. */
@AndroidEntryPoint
class CleanupJobService : JobService() {
    @Inject
    lateinit var cleanup: BackgroundCleanup

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            cleanup.run()
            jobFinished(params, false)
        }
        return true
    }

    /** An interrupted cleanup is still due at the next run. */
    override fun onStopJob(params: JobParameters): Boolean {
        scope.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
