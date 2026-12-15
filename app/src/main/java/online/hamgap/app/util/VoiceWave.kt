package online.hamgap.app.util

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/** Length and bar heights of a recorded voice note, read from the finished file. */
data class VoiceInfo(val durationMs: Long, val waveform: List<Int>)

object VoiceWave {

    const val BARS = 40

    /**
     * Decodes the m4a once and folds it into [BARS] loudness bars (0..100). Any failure falls
     * back to a flat, still readable wave, so a sent voice note never depends on this step.
     */
    fun analyze(file: File, fallbackDurationMs: Long): VoiceInfo {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i
                    format = f
                    break
                }
            }
            if (track < 0 || format == null) return fallback(fallbackDurationMs)
            extractor.selectTrack(track)

            val durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION) / 1000L
            } else {
                fallbackDurationMs
            }.takeIf { it > 0 } ?: fallbackDurationMs

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return fallback(durationMs)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val totalUs = durationMs * 1000L
            val peaks = FloatArray(BARS)
            val counts = IntArray(BARS)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var guard = 0

            while (!outputDone && guard < 20_000) {
                guard++
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val out = codec.dequeueOutputBuffer(info, 5_000)
                if (out >= 0) {
                    if (info.size > 0 && totalUs > 0) {
                        val buffer = codec.getOutputBuffer(out)!!
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val shorts = buffer.asShortBuffer()
                        var sum = 0.0
                        val n = shorts.remaining()
                        for (k in 0 until n) {
                            val v = shorts.get().toInt()
                            sum += (v * v).toDouble()
                        }
                        if (n > 0) {
                            val rms = sqrt(sum / n).toFloat()
                            val bar = ((info.presentationTimeUs * BARS) / totalUs)
                                .toInt().coerceIn(0, BARS - 1)
                            if (rms > peaks[bar]) peaks[bar] = rms
                            counts[bar]++
                        }
                    }
                    codec.releaseOutputBuffer(out, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }

            val max = peaks.max()
            if (max <= 0f) return fallback(durationMs)
            val bars = peaks.map { p ->
                // A square root keeps quiet speech visible next to loud peaks.
                val level = sqrt((p / max).toDouble())
                (12 + level * 88).toInt().coerceIn(12, 100)
            }
            return VoiceInfo(durationMs, bars)
        } catch (_: Throwable) {
            return fallback(fallbackDurationMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** A gentle, repeatable pattern; also used to draw old voice notes that carry no wave. */
    fun placeholder(seed: Int = 0): List<Int> = List(BARS) { i ->
        val v = abs(((i * 37 + seed * 11) % 23) - 11)
        (26 + v * 5).coerceIn(14, 90)
    }

    private fun fallback(durationMs: Long) = VoiceInfo(durationMs, placeholder())
}
