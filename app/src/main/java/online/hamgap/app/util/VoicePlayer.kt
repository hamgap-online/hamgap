package online.hamgap.app.util

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One shared player for every voice card: starting a note stops the one that was playing,
 * like Telegram. The state is plain Compose state, so cards redraw by themselves.
 */
object VoicePlayer {

    /** Id of the message that is loading or playing, or null. */
    var activeId by mutableStateOf<String?>(null)
        private set

    var loading by mutableStateOf(false)
        private set

    var playing by mutableStateOf(false)
        private set

    /** 0f..1f of the active note. */
    var progress by mutableStateOf(0f)
        private set

    var failed by mutableStateOf<String?>(null)
        private set

    private var player: MediaPlayer? = null
    private var knownDurationMs = 0L

    fun isActive(id: String) = activeId == id

    fun toggle(id: String, url: String, durationMs: Long) {
        if (activeId == id) {
            val p = player
            if (p != null && !loading) {
                if (playing) {
                    runCatching { p.pause() }
                    playing = false
                } else {
                    runCatching { p.start() }
                    playing = true
                }
                return
            }
            if (loading) return
        }
        start(id, url, durationMs)
    }

    private fun start(id: String, url: String, durationMs: Long) {
        stop()
        failed = null
        activeId = id
        loading = true
        playing = false
        progress = 0f
        knownDurationMs = durationMs
        val p = MediaPlayer()
        player = p
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            p.setDataSource(url)
            p.setOnPreparedListener {
                if (player !== p) return@setOnPreparedListener
                loading = false
                if (p.duration > 0) knownDurationMs = p.duration.toLong()
                runCatching { p.start() }
                playing = true
            }
            p.setOnCompletionListener {
                if (player !== p) return@setOnCompletionListener
                playing = false
                progress = 0f
                activeId = null
                release()
            }
            p.setOnErrorListener { _, _, _ ->
                if (player === p) {
                    failed = "پخش صدا ممکن نشد"
                    stop()
                }
                true
            }
            p.prepareAsync()
        } catch (_: Throwable) {
            failed = "پخش صدا ممکن نشد"
            stop()
        }
    }

    /** Called about ten times a second by the active card; returns elapsed milliseconds. */
    fun tick(): Long {
        val p = player ?: return 0L
        if (loading) return 0L
        val pos = runCatching { p.currentPosition }.getOrDefault(0)
        val total = if (knownDurationMs > 0) knownDurationMs else runCatching { p.duration.toLong() }.getOrDefault(0L)
        progress = if (total > 0) (pos.toFloat() / total).coerceIn(0f, 1f) else 0f
        return pos.toLong()
    }

    fun seekTo(fraction: Float) {
        val p = player ?: return
        if (loading) return
        val total = if (knownDurationMs > 0) knownDurationMs else runCatching { p.duration.toLong() }.getOrDefault(0L)
        if (total <= 0) return
        runCatching { p.seekTo((total * fraction.coerceIn(0f, 1f)).toInt()) }
        progress = fraction.coerceIn(0f, 1f)
    }

    fun clearFailure() {
        failed = null
    }

    fun stop() {
        release()
        activeId = null
        loading = false
        playing = false
        progress = 0f
    }

    private fun release() {
        val p = player
        player = null
        if (p != null) {
            runCatching { p.setOnPreparedListener(null) }
            runCatching { p.setOnCompletionListener(null) }
            runCatching { p.setOnErrorListener(null) }
            runCatching { p.stop() }
            runCatching { p.release() }
        }
    }
}
