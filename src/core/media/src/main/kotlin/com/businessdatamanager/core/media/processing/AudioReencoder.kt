package com.businessdatamanager.core.media.processing

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.time.Duration

/**
 * Re-encodes any audio file the platform can decode to AAC-LC, mono, 64 kbps in an MPEG-4 container
 * (`claude/features/capture.md`, *Audio*), only with the platform codecs (`MediaExtractor`, `MediaCodec`,
 * `MediaMuxer`). The new file carries no metadata: nothing of the source is copied but the sound. Sources above
 * 48 kHz are resampled to 48 kHz (AAC-LC's highest common rate) by linear interpolation; this is sample arithmetic,
 * not a codec. Runs on the calling thread; call it off the main thread.
 */
internal class AudioReencoder {
    /**
     * Stops soon after [limit]: a damaged or crafted file can hold far more sound than its header says, which would
     * fill the storage.
     *
     * @return the duration of the written clip in microseconds; above [limit] when the source is longer
     * @throws IOException when the source has no decodable audio track or the target cannot be written
     */
    fun reencode(source: File, target: File, limit: Duration): Long {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(source.absolutePath)
            val track = audioTrack(extractor)
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val decoder = decoder(format)
            return try {
                decoder.configure(format, null, null, 0)
                decoder.start()
                Transcoding(extractor, decoder, target, limit.inWholeMicroseconds).run()
            } finally {
                decoder.release()
            }
        } catch (expected: RuntimeException) {
            // The platform has no common type for broken streams, missing or impossible header values and codec errors.
            throw IOException("decoding failed", expected)
        } finally {
            extractor.release()
        }
    }

    /** The first audio track; unsupported formats count as broken input. */
    private fun audioTrack(extractor: MediaExtractor): Int = (0 until extractor.trackCount).firstOrNull {
        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
    } ?: throw IOException("no audio track")

    /** A platform decoder for the track; an unsupported format counts as unreadable input. */
    private fun decoder(format: MediaFormat): MediaCodec = try {
        MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
    } catch (e: IllegalArgumentException) {
        throw IOException("unsupported audio", e)
    }

    /** One decode–downmix–encode–mux run. */
    private class Transcoding(
        private val extractor: MediaExtractor,
        private val decoder: MediaCodec,
        target: File,
        private val limitUs: Long
    ) {
        private val muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private val info = MediaCodec.BufferInfo()
        private var encoder: MediaCodec? = null
        private var resampler: Resampler? = null
        private var channels = 1
        private var floatPcm = false
        private var muxerTrack = -1
        private var inputDone = false
        private var decoderDone = false
        private var encoderDone = false
        private var endQueued = false
        private var pending: ShortArray = ShortArray(0)
        private var samplesQueued = 0L
        private var lastPtsUs = 0L
        private var lastProgress = System.nanoTime()

        fun run(): Long {
            try {
                while (!encoderDone) {
                    if (!inputDone) feedDecoder()
                    // The encoder takes less at once than some decoders give, so the rest would pile up in the memory.
                    if (!decoderDone && pending.size < MAX_PENDING) drainDecoder()
                    encoder?.let { feedEncoder(it) }
                    encoder?.let { drainEncoder(it) }
                    if (decoderDone && encoder == null) throw IOException("no audio decoded")
                    if (System.nanoTime() - lastProgress > STALL_NANOS) throw IOException("the codec hangs")
                    val written = samplesQueued * MICROS / sampleRate
                    if (written > limitUs) return written
                }
                return lastPtsUs
            } finally {
                encoder?.release()
                if (muxerTrack >= 0) muxer.stop()
                muxer.release()
            }
        }

        private fun feedDecoder() {
            val index = decoder.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) return
            lastProgress = System.nanoTime()
            val buffer = requireNotNull(decoder.getInputBuffer(index))
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) {
                decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
        }

        private fun drainDecoder() {
            val index = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index >= 0) lastProgress = System.nanoTime()
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> startEncoder(decoder.outputFormat)

                index >= 0 -> {
                    if (info.size > 0) {
                        val pcm = requireNotNull(decoder.getOutputBuffer(index))
                        pcm.position(info.offset).limit(info.offset + info.size)
                        append(mono(pcm.slice().order(ByteOrder.nativeOrder())))
                    }
                    decoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decoderDone = true
                }
            }
        }

        private fun startEncoder(decoded: MediaFormat) {
            if (encoder != null) return
            channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            floatPcm = decoded.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            val sourceRate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            require(channels > 0 && sourceRate > 0) { "impossible header" }
            val rate = minOf(sourceRate, MAX_SAMPLE_RATE)
            if (rate != sourceRate) resampler = Resampler(sourceRate, rate)
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT_BYTES)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            sampleRate = rate
        }

        private var sampleRate = 1

        /** Mono 16-bit samples: the average of all channels. */
        private fun mono(pcm: ByteBuffer): ShortArray {
            val frames: Int
            val out: ShortArray
            if (floatPcm) {
                val floats = pcm.asFloatBuffer()
                frames = floats.remaining() / channels
                out = ShortArray(frames) { frame ->
                    val sum = (0 until channels).sumOf { floats.get(frame * channels + it).toDouble() }
                    (sum / channels * Short.MAX_VALUE).toInt().coerceIn(
                        Short.MIN_VALUE.toInt(),
                        Short.MAX_VALUE.toInt()
                    )
                        .toShort()
                }
            } else {
                val shorts = pcm.asShortBuffer()
                frames = shorts.remaining() / channels
                out = ShortArray(frames) { frame ->
                    ((0 until channels).sumOf { shorts.get(frame * channels + it).toInt() } / channels).toShort()
                }
            }
            return resampler?.process(out) ?: out
        }

        private fun append(samples: ShortArray) {
            pending += samples
        }

        private fun feedEncoder(codec: MediaCodec) {
            if (endQueued || (pending.isEmpty() && !decoderDone)) return
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) return
            lastProgress = System.nanoTime()
            val buffer = requireNotNull(codec.getInputBuffer(index)).order(ByteOrder.nativeOrder())
            val count = minOf(pending.size, buffer.remaining() / Short.SIZE_BYTES)
            buffer.asShortBuffer().put(pending, 0, count)
            val ptsUs = samplesQueued * MICROS / sampleRate
            pending = pending.copyOfRange(count, pending.size)
            samplesQueued += count
            val last = decoderDone && pending.isEmpty()
            val flags = if (last) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
            endQueued = last
            codec.queueInputBuffer(index, 0, count * Short.SIZE_BYTES, ptsUs, flags)
        }

        private fun drainEncoder(codec: MediaCodec) {
            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index >= 0) lastProgress = System.nanoTime()
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    muxerTrack = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }

                index >= 0 -> {
                    val data = requireNotNull(codec.getOutputBuffer(index))
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (!isConfig && info.size > 0 && muxerTrack >= 0) {
                        data.position(info.offset).limit(info.offset + info.size)
                        muxer.writeSampleData(muxerTrack, data, info)
                        lastPtsUs = maxOf(lastPtsUs, info.presentationTimeUs)
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        encoderDone = true
                        lastPtsUs = samplesQueued * MICROS / sampleRate
                    }
                }
            }
        }
    }

    /** Linear interpolation from [from] Hz down to [to] Hz, keeping its position across blocks. */
    internal class Resampler(private val from: Int, private val to: Int) {
        private var position = 0.0
        private var previous: Short = 0

        fun process(input: ShortArray): ShortArray {
            val step = from.toDouble() / to
            val out = ArrayList<Short>((input.size.toLong() * to / from).toInt() + 1)
            while (position < input.size) {
                val index = position.toInt()
                val fraction = position - index
                val before = if (index == 0) previous else input[index - 1]
                val after = input[index]
                out += (before + (after - before) * fraction).toInt().toShort()
                position += step
            }
            position -= input.size
            if (input.isNotEmpty()) previous = input.last()
            return out.toShortArray()
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val BIT_RATE = 64_000
        const val MAX_SAMPLE_RATE = 48_000
        const val MAX_INPUT_BYTES = 16 * 1024
        const val MICROS = 1_000_000L

        /** One second at [MAX_SAMPLE_RATE]. */
        const val MAX_PENDING = MAX_SAMPLE_RATE
        const val STALL_NANOS = 10_000_000_000L
    }
}
