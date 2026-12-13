package online.hamgap.app.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Records a voice note into the app cache with the platform recorder, then hands the file to
 * the normal upload path. Nothing is kept after sending or cancelling.
 */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var output: File? = null
    private var startedAt = 0L

    val elapsedMs: Long
        get() = if (startedAt == 0L) 0L else System.currentTimeMillis() - startedAt

    fun start(): Result<File> = runCatching {
        release()
        val file = File(context.cacheDir, "voice-" + System.currentTimeMillis() + ".m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.setAudioSource(MediaRecorder.AudioSource.MIC)
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        rec.setAudioEncodingBitRate(64_000)
        rec.setAudioSamplingRate(44_100)
        rec.setOutputFile(file.absolutePath)
        rec.prepare()
        rec.start()
        recorder = rec
        output = file
        startedAt = System.currentTimeMillis()
        file
    }.onFailure {
        val failed = output
        release()
        failed?.delete()
    }

    /** Stops and returns the file only when it is long enough to be worth sending. */
    fun stop(): File? {
        val duration = elapsedMs
        val file = output
        runCatching { recorder?.stop() }
        release()
        return file?.takeIf { duration >= MIN_MS && it.exists() && it.length() > 0 }
    }

    fun cancel() {
        val file = output
        runCatching { recorder?.stop() }
        release()
        file?.delete()
    }

    fun release() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        output = null
        startedAt = 0L
    }

    companion object {
        const val MIN_MS = 700L
        const val MAX_MS = 120_000L
    }
}
