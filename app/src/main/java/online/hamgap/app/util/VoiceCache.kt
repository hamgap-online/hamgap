package online.hamgap.app.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * ذخیره‌ی دائمی پیام‌های صوتی روی گوشی.
 *
 * هر ویس فقط یک‌بار دانلود می‌شود؛ از آن به بعد همان فایل روی حافظه‌ی داخلی اپ
 * پخش می‌شود، پس هم پخش دوباره اینترنت مصرف نمی‌کند و هم ویس بدون اینترنت در
 * دسترس است. کلید هر فایل هش آدرسش است، پس اگر لینک عوض شود فایل تازه دانلود
 * می‌شود و دو لینک مختلف هرگز با هم قاطی نمی‌شوند.
 *
 * حجم کش سقف دارد: وقتی از [MAX_BYTES] بگذرد، قدیمی‌ترین فایل‌ها پاک می‌شوند تا
 * حافظه‌ی گوشی پر نشود.
 */
object VoiceCache {

    private const val DIR = "voice"
    private const val MAX_BYTES = 120L * 1024 * 1024

    private val locks = HashMap<String, Mutex>()

    private fun lockFor(key: String): Mutex = synchronized(locks) {
        locks.getOrPut(key) { Mutex() }
    }

    private fun folder(context: Context): File =
        File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    /** نام پایدار و ایمن برای یک لینک. */
    private fun key(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    /** پسوند فایل: از نام فایل یا آدرس؛ برای پخش اهمیتی ندارد ولی نگه‌داشتنش بهتر است. */
    private fun extension(url: String, fileName: String?): String {
        val source = fileName?.takeIf { it.isNotBlank() } ?: url
        val ext = source.substringBefore('?').substringAfterLast('.', "")
        return if (ext.length in 1..5 && ext.all { it.isLetterOrDigit() }) ext.lowercase() else "m4a"
    }

    /** فایل ذخیره‌شده برای این لینک، اگر قبلاً دانلود شده باشد. */
    fun find(context: Context, url: String): File? {
        if (url.isBlank()) return null
        val key = key(url)
        val match = folder(context).listFiles()?.firstOrNull {
            it.isFile && it.name.startsWith("$key.") && it.length() > 0
        }
        return match
    }

    /**
     * فایل محلی این لینک را برمی‌گرداند؛ اگر نبود یک‌بار دانلود و ذخیره می‌کند.
     * دانلود هم‌زمان دو کارت یکسان دوباره انجام نمی‌شود.
     */
    suspend fun ensure(context: Context, url: String, fileName: String? = null): File {
        require(url.isNotBlank()) { "آدرس صدا خالی است" }
        find(context, url)?.let { return it }
        val key = key(url)
        return lockFor(key).withLock {
            find(context, url)?.let { return@withLock it }
            val bytes = withContext(Dispatchers.IO) { download(url) }
            check(bytes.isNotEmpty()) { "فایل صدا خالی است" }
            withContext(Dispatchers.IO) {
                val target = File(folder(context), "$key.${extension(url, fileName)}")
                val part = File(folder(context), target.name + ".part")
                part.writeBytes(bytes)
                if (target.exists()) target.delete()
                check(part.renameTo(target)) { "ذخیره‌ی صدا ممکن نشد" }
                prune(context)
                target
            }
        }
    }

    /** فقط اگر فایل هست برمی‌گرداند و هیچ دانلودی نمی‌کند؛ برای پیش‌بارگذاری. */
    suspend fun prefetch(context: Context, url: String, fileName: String? = null) {
        if (url.isBlank() || find(context, url) != null) return
        runCatching { ensure(context, url, fileName) }
    }

    private fun download(url: String): ByteArray {
        var target = url
        repeat(3) {
            val connection = (URL(target).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Hamgap")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) error("دریافت صدا ممکن نشد ($code)")
                val type = connection.contentType.orEmpty()
                val body = connection.inputStream.use { it.readBytes() }
                // لینک‌های Drive برای فایل‌های بزرگ‌تر یک صفحه‌ی تأیید می‌فرستند، نه خود فایل.
                if (type.contains("text/html", ignoreCase = true)) {
                    val confirm = Regex("confirm=([0-9A-Za-z_-]+)").find(String(body))
                    if (confirm != null) {
                        target = if (url.contains('?')) {
                            "$url&confirm=${confirm.groupValues[1]}"
                        } else {
                            "$url?confirm=${confirm.groupValues[1]}"
                        }
                        return@repeat
                    }
                    error("دریافت صدا ممکن نشد")
                }
                return body
            } finally {
                connection.disconnect()
            }
        }
        error("دریافت صدا ممکن نشد")
    }

    /** وقتی کش از سقف گذشت، قدیمی‌ترین فایل‌ها حذف می‌شوند. */
    private fun prune(context: Context) {
        val files = folder(context).listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total <= MAX_BYTES) return@forEach
            total -= file.length()
            runCatching { file.delete() }
        }
    }
}
