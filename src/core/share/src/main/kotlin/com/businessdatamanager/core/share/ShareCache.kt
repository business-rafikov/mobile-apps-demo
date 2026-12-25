package com.businessdatamanager.core.share

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The files handed to other apps, in `cacheDir/export/` (`claude/features/sharing.md`, *Temp-file cleanup*). The
 * receiving app reads a file after the hand-over, so it is swept later, never right away. It also removes what an ended
 * process left of the photos and recordings being taken, which are deleted right after use otherwise.
 *
 * @param captures their folder (`claude/features/capture.md`)
 */
@Singleton
class ShareCache internal constructor(
    private val directory: File,
    private val captures: File,
    private val clock: Clock
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        directory = context.cacheDir.resolve(DIRECTORY),
        captures = context.cacheDir.resolve(CAPTURES),
        clock = Clock.systemUTC()
    )

    /** The file [name] in the folder, which exists afterwards. */
    fun file(name: String): File {
        directory.mkdirs()
        return directory.resolve(name)
    }

    /**
     * On cold start.
     *
     * @param isRestored the screen continues an ended process, which may have waited for a picture of the camera
     */
    fun clear(isRestored: Boolean) {
        directory.listFiles()?.forEach { it.delete() }
        if (!isRestored) captures.listFiles()?.forEach { it.delete() }
    }

    /** When the app returns to the foreground. A file still being written is newer than [MAX_AGE]. */
    fun sweep() = sweep(directory, MAX_AGE)

    /** While the app stays closed. The camera may still be open with a picture for the app. */
    fun sweepInBackground() {
        sweep()
        sweep(captures, MAX_CAPTURE_AGE)
    }

    private fun sweep(folder: File, maxAge: Duration) {
        val oldest = clock.instant() - maxAge
        folder.listFiles()?.filter { Instant.ofEpochMilli(it.lastModified()) < oldest }?.forEach { it.delete() }
    }

    companion object {
        const val DIRECTORY = "export"
        const val CAPTURES = "tmp"
        val MAX_AGE: Duration = Duration.ofHours(1)
        val MAX_CAPTURE_AGE: Duration = Duration.ofDays(1)
    }
}
