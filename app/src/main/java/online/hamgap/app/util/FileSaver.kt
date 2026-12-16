package online.hamgap.app.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * دانلود فایل داخل خود اپ.
 *
 * قبلاً کلیک روی کارت فایل، لینک Drive را به کروم می‌داد. حالا فایل داخل اپ گرفته
 * می‌شود و روی گوشی می‌نشیند: در اندروید ۱۰ به بالا در پوشه‌ی Downloads/Hamgap
 * (با MediaStore، پس در برنامه‌ی فایل‌ها و Downloads دیده می‌شود) و در نسخه‌های
 * قدیمی‌تر در پوشه‌ی خود اپ. وضعیت دانلود در [state] است تا صفحه‌ی چت همان
 * حلقه‌ی دایره‌ای را نشان دهد.
 */
object FileSaver {

    data class Download(
        val name: String,
        val progress: Float = 0f,
        val failed: Boolean = false,
        val done: Boolean = false,
        val uri: Uri? = null,
        val folder: String = ""
    )

    var state by mutableStateOf<Download?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun clear() {
        state = null
    }

    /** دانلود را شروع می‌کند؛ اگر همین فایل در حال دانلود باشد دوباره شروع نمی‌شود. */
    fun start(context: Context, url: String, name: String) {
        val running = state
        if (running != null && running.name == name && !running.failed && !running.done) return
        if (url.isBlank()) {
            state = Download(name = name, failed = true)
            return
        }
        val app = context.applicationContext
        val safeName = name.ifBlank { "file-" + System.currentTimeMillis() }
        state = Download(name = safeName)
        scope.launch {
            var last = 0f
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    fetch(url) { fraction ->
                        // هر درصد یک‌بار به UI می‌رود تا رندر بی‌دلیل تکرار نشود.
                        if (fraction - last >= 0.01f || fraction >= 1f) {
                            last = fraction
                            state = state?.copy(progress = fraction)
                        }
                    }
                }
                withContext(Dispatchers.IO) { save(app, safeName, bytes) }
            }
            state = result.fold(
                onSuccess = { saved ->
                    Download(
                        name = safeName,
                        progress = 1f,
                        done = true,
                        uri = saved.uri,
                        folder = saved.folder
                    )
                },
                onFailure = { Download(name = safeName, failed = true) }
            )
        }
    }

    /** فایل ذخیره‌شده را با اپ مناسب گوشی باز می‌کند. */
    fun open(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** پوشه‌ی دانلودهای گوشی را باز می‌کند. */
    fun openFolder(context: Context) {
        val intent = Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { open(context, Uri.parse("content://downloads/public_downloads")) }
    }

    private class Saved(val uri: Uri, val folder: String)

    private fun save(context: Context, name: String, bytes: ByteArray): Saved {
        val mime = guessMime(name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relative = Environment.DIRECTORY_DOWNLOADS + "/Hamgap"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, relative)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("پوشه‌ی دانلود در دسترس نیست")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("نوشتن فایل ممکن نشد")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return Saved(uri, "Downloads/Hamgap")
        }

        // اندروید ۹ و پایین‌تر: پوشه‌ی مخصوص خود اپ، بدون اجازه‌ی اضافه.
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            "Hamgap"
        )
        dir.mkdirs()
        val file = File(dir, name)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        return Saved(uri, "Android/data/" + context.packageName + "/files/Download/Hamgap")
    }

    /**
     * لینک Drive را می‌گیرد: ریدایرکت‌ها را دنبال می‌کند و اگر گوگل صفحه‌ی
     * «تأیید دانلود» داد، توکنش را برمی‌دارد و دوباره می‌گیرد.
     */
    private fun fetch(url: String, onProgress: (Float) -> Unit): ByteArray {
        var current = url
        var confirm = ""
        repeat(6) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val next = connection.getHeaderField("Location") ?: error("لینک مقصد ندارد")
                    current = URL(URL(current), next).toString()
                    return@repeat
                }
                if (code !in 200..299) error("دانلود ناموفق بود ($code)")
                val type = connection.contentType.orEmpty()
                val length = connection.contentLengthLong
                val buffer = ByteArray(16 * 1024)
                val out = java.io.ByteArrayOutputStream(
                    if (length in 1..40_000_000) length.toInt() else 64 * 1024
                )
                var sent = 0L
                connection.inputStream.use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        sent += read
                        if (length > 0) onProgress((sent.toFloat() / length).coerceIn(0f, 1f))
                    }
                }
                val bytes = out.toByteArray()
                // صفحه‌ی HTML یعنی گوگل منتظر تأیید است، نه خود فایل.
                if (type.contains("text/html") && confirm.isEmpty()) {
                    val html = String(bytes, Charsets.UTF_8)
                    val token = Regex("confirm=([0-9A-Za-z_-]+)").find(html)?.groupValues?.getOrNull(1)
                    if (token != null) {
                        confirm = token
                        current = if (url.contains("confirm=")) url
                        else url + (if (url.contains("?")) "&" else "?") + "confirm=" + token
                        return@repeat
                    }
                }
                onProgress(1f)
                return bytes
            } finally {
                connection.disconnect()
            }
        }
        error("دانلود کامل نشد")
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "rar" -> "application/x-rar-compressed"
            "apk" -> "application/vnd.android.package-archive"
            "mp4" -> "video/mp4"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    /** نام فایل از آدرس، وقتی پیام نامی نداشت. */
    fun nameFromUrl(url: String): String {
        val raw = url.substringAfterLast('/').substringBefore('?')
        return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            .ifBlank { "file-" + System.currentTimeMillis() }
    }
}
