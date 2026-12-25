package com.businessdatamanager.core.media

import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.testing.FakeAttachments
import com.businessdatamanager.core.testing.FakeAudioDevices
import com.businessdatamanager.core.testing.FakeDiagnostics
import com.businessdatamanager.core.testing.FakeDrafts
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Failing data and files end a media action with a message, never the app. */
@RunWith(RobolectricTestRunner::class)
class MediaFailuresTest {
    private val events = mutableListOf<MediaEvent>()
    private val diagnostics = FakeDiagnostics()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val jobs = MediaJobs(scope, diagnostics, events::add)

    private inner class Failing(private val clip: suspend () -> SeekableByteChannel) :
        RecordAttachments by FakeAttachments(FakeDrafts(), OwnerTable.ITEMS) {
        override suspend fun openClip(clipId: String) = clip()

        override suspend fun thumbnail(photoId: String, maxEdgePx: Int) =
            throw IllegalArgumentException("unknown photo")
    }

    private class Clip : SeekableByteChannel {
        var closed = false

        override fun isOpen() = !closed

        override fun close() {
            closed = true
        }

        override fun read(target: ByteBuffer) = -1

        override fun write(source: ByteBuffer) = 0

        override fun position() = 0L

        override fun position(position: Long) = this

        override fun size() = 0L

        override fun truncate(size: Long) = this
    }

    private fun audio(attachments: RecordAttachments) =
        AudioSession(scope, FakeAudioDevices(), attachments, null, diagnostics, {}, events::add)

    @Test
    fun aFailedActionShowsAMessageAndEndsTheBusyState() {
        jobs.run { throw SQLiteFullException() }
        jobs.run { throw SQLiteException() }

        assertEquals(listOf(MediaEvent.STORAGE_FULL, MediaEvent.SAVE_FAILED), events)
        assertFalse(jobs.processing.value)
    }

    @Test
    fun aMissingPhotoHasNoThumbnail() {
        val editor = AttachmentEditor(jobs, Failing { Clip() }, { "id" }, diagnostics, events::add)

        assertNull(runBlocking { editor.thumbnail("gone") })
    }

    @Test
    fun aMissingClipIsNotPlayed() {
        audio(Failing { throw IllegalArgumentException("unknown clip") }).play("gone")

        assertEquals(listOf(MediaEvent.PLAYBACK_FAILED), events)
    }

    @Test
    fun aClipOpenedAfterLeavingTheScreenIsNotPlayed() {
        val opened = CompletableDeferred<Unit>()
        val clip = Clip()
        val session = audio(
            Failing {
                runCatching { opened.await() }
                clip
            }
        )

        session.play("clip")
        session.release()

        assertTrue(clip.closed)
        assertNull(session.state.value.playingClipId)
        assertTrue(events.isEmpty())
    }
}
