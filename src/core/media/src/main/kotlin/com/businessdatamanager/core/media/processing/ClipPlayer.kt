package com.businessdatamanager.core.media.processing

import android.media.MediaDataSource
import android.media.MediaPlayer
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

/**
 * Plays one stored clip at a time with `MediaPlayer` (`claude/features/capture.md`, *Audio*, *Playback*). The clip is
 * read through a seekable channel that decrypts on the fly; it is never written to a plaintext file.
 */
internal class ClipPlayer {
    private var player: MediaPlayer? = null

    /**
     * Starts [channel] (closed when playback ends or [stop] is called); [onEnd] runs when the clip has finished.
     *
     * @throws IOException when the clip cannot be played
     */
    fun play(channel: SeekableByteChannel, onEnd: () -> Unit) {
        stop()
        val media = MediaPlayer()
        try {
            media.setDataSource(ChannelDataSource(channel))
            media.setOnCompletionListener {
                stop()
                onEnd()
            }
            media.prepare()
            media.start()
            player = media
        } catch (expected: RuntimeException) {
            // Its native side reports unknown errors with this general type.
            media.release()
            channel.close()
            throw IOException("playback failed", expected)
        } catch (e: IOException) {
            media.release()
            channel.close()
            throw e
        }
    }

    fun stop() {
        player?.release()
        player = null
    }

    /** Random access to the decrypted clip for `MediaPlayer`. */
    private class ChannelDataSource(private val channel: SeekableByteChannel) : MediaDataSource() {
        @Synchronized
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= channel.size()) return END
            channel.position(position)
            val target = ByteBuffer.wrap(buffer, offset, size)
            while (target.hasRemaining()) {
                if (channel.read(target) < 0) break
            }
            return (target.position() - offset).takeIf { it > 0 } ?: END
        }

        @Synchronized
        override fun getSize(): Long = channel.size()

        @Synchronized
        override fun close() = channel.close()
    }

    private companion object {
        const val END = -1
    }
}
