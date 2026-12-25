package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.record.RecordId
import java.nio.channels.Channels
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data by lazy { TestData(folder.root) }
    private val record = Owner.item(RecordId.random())

    private fun clip() = folder.newFile().withContent(byteArrayOf(7, 8, 9))

    private inline fun <reified T : Throwable> assertFails(block: () -> Unit) {
        try {
            block()
            fail("expected ${T::class.simpleName}")
        } catch (e: Throwable) {
            if (e !is T) throw e
        }
    }

    @After
    fun tearDown() = data.close()

    @Test
    fun storesClipsWithDuration() = runBlocking {
        val audio = data.audio()
        data.encryption.encrypted = true
        val clip = audio.add(record, clip(), 90.seconds)

        assertEquals(90.seconds, audio.list(record).single().duration)
        val content = Channels.newInputStream(audio.open(clip.id)).use { it.readBytes() }
        assertArrayEquals(byteArrayOf(7, 8, 9), content)
    }

    @Test
    fun encryptedClipsCanBeReadAtAnyPosition() = runBlocking {
        val audio = data.audio()
        data.encryption.encrypted = true
        val content = ByteArray(20_000) { (it % 251).toByte() }
        val source = folder.newFile().apply { writeBytes(content) }
        val clip = audio.add(record, source, 1.seconds)

        val tail = audio.open(clip.id).use { channel ->
            channel.position(15_000)
            val buffer = java.nio.ByteBuffer.allocate(5_000)
            while (buffer.hasRemaining() && channel.read(buffer) >= 0) Unit
            buffer.array()
        }

        assertArrayEquals(content.copyOfRange(15_000, 20_000), tail)
    }

    @Test
    fun durationAndCountLimitsAreEnforced() = runBlocking {
        val audio = data.audio()
        assertFails<AudioNotAllowedException> { runBlocking { audio.add(record, clip(), 2.minutes + 1.seconds) } }
        assertFails<AudioNotAllowedException> { runBlocking { audio.add(record, clip(), Duration.ZERO) } }
        audio.add(record, clip(), 2.minutes)
        audio.add(record, clip(), 1.seconds)
        assertFails<AttachmentLimitException> { runBlocking { audio.add(record, clip(), 1.seconds) } }
    }

    @Test
    fun domainWithoutAudioRejectsClips() = runBlocking {
        assertFails<AudioNotAllowedException> {
            runBlocking { data.audio(policy = null).add(record, clip(), 1.seconds) }
        }
    }
}
