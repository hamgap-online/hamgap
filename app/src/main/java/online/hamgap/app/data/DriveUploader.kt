package online.hamgap.app.data

import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** What the bridge answers: a link for any file, plus an image link when it is a photo. */
class UploadedFile(val url: String, val imageUrl: String?)

/**
 * اینترنت قطع یا ناپایدار بود و فایل به سرور نرسید. خطای موقت است: همان فایل بعداً
 * بدون هیچ تغییری دوباره فرستاده می‌شود، پس صفحه‌ی چت به‌جای حذف کارت، دکمه‌ی
 * «تلاش مجدد» نشان می‌دهد. پیامش فارسی است تا متن خام انگلیسی سیستم (مثل
 * «Failed to connect to …») هرگز به کاربر نرسد.
 */
class NetworkFailure(cause: Throwable? = null) :
    IOException("اینترنت وصل نیست یا ضعیف است. فایل نرفت؛ دکمه‌ی تلاش مجدد را بزن.", cause)

/**
 * Uploads a photo or any other file to Google Drive through a tiny Apps Script
 * bridge (apps-script/Code.gs). Only the returned public link is kept in Firestore.
 *
 * مقصد آپلود دیگر در کد نیست: مدیر در پنل مدیریت چند حساب Drive ثبت می‌کند و یکی
 * را فعال می‌کند. آدرس و رمز حساب فعال از `storage_config/active` خوانده می‌شود
 * ([StorageConfig]) و اگر چیزی تنظیم نشده باشد، همین پل پیش‌فرض پایین استفاده
 * می‌شود؛ پس اپ هرگز به‌خاطر تنظیم نبودن پنل از کار نمی‌افتد.
 *
 * Apps Script answers a POST with a 302 to an echo URL, so the redirect is followed
 * manually with a GET; a plain redirect handler would drop the request body.
 */
object DriveUploader {

    // پل پیش‌فرض اپ. با فعال کردن یک حساب در پنل مدیریت، این مقدار کنار گذاشته می‌شود.
    private const val DEFAULT_ENDPOINT =
        "https://script.google.com/macros/s/AKfycbwEtpGKXLsoJSYQFuxe7ln9NsoKNNoyKmnMIoBRziYO4rZZfbJcZ0fhHbENrzm29NRUlg/exec"

    // Shared secret of the default bridge. Rotate it in the script and here together.
    private const val DEFAULT_SECRET = "HG-7xP9mQ2vL8kR4wN6zT1aB5cY3uF0jD8"

    /** The bridge refuses a base64 body over 8 MB, so a real file can be at most ~6 MB. */
    const val MAX_BYTES = 6L * 1024 * 1024
    const val TOO_LARGE = "فایل بزرگ‌تر از ۶ مگابایت است"

    /** اندازه‌ی هر تکه در نوشتن بدنه؛ فقط برای گزارش درصد ارسال است. */
    private const val CHUNK = 16 * 1024

    private const val DRIVE_DOWNLOAD = "https://drive.google.com/uc?export=download&id="
    private const val IMAGE_CDN = "https://lh3.googleusercontent.com/d/"

    fun isConfigured(): Boolean = DEFAULT_ENDPOINT.startsWith("https://")

    /** نام حسابی که فایل‌های تازه در آن ذخیره می‌شوند؛ برای نمایش در خطاها. */
    suspend fun activeAccountName(): String =
        StorageConfig.current()?.name?.takeIf { it.isNotBlank() } ?: "حساب پیش‌فرض"

    /** Sends the bytes with their real name and type so Drive keeps the extension. */
    suspend fun upload(
        bytes: ByteArray,
        name: String,
        mime: String,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedFile> =
        runCatching {
            check(isConfigured()) { "فضای فایل هنوز وصل نشده است" }
            if (bytes.size > MAX_BYTES) error(TOO_LARGE)

            val target = target(force = false)
            try {
                sendOrFail(target, bytes, name, mime, onProgress)
            } catch (denied: BridgeUnauthorized) {
                // رمز حساب عوض شده است؛ یک‌بار مقدار تازه را از Firestore بخوان.
                StorageConfig.forget()
                onProgress(0f)
                sendOrFail(target(force = true), bytes, name, mime, onProgress)
            }
        }

    /** هر خطای ورودی/خروجی شبکه را به [NetworkFailure] فارسی تبدیل می‌کند. */
    private fun sendOrFail(
        target: StorageTarget,
        bytes: ByteArray,
        name: String,
        mime: String,
        onProgress: (Float) -> Unit
    ): UploadedFile = try {
        send(target, bytes, name, mime, onProgress)
    } catch (error: IOException) {
        throw NetworkFailure(error)
    }

    /** حساب فعال، یا پل پیش‌فرض وقتی مدیری حسابی را فعال نکرده است. */
    private suspend fun target(force: Boolean): StorageTarget {
        val active = StorageConfig.current(force)
        return active ?: StorageTarget(
            accountId = "",
            name = "حساب پیش‌فرض",
            email = "",
            endpoint = DEFAULT_ENDPOINT,
            secret = DEFAULT_SECRET,
            folder = ""
        )
    }

    private fun send(
        target: StorageTarget,
        bytes: ByteArray,
        name: String,
        mime: String,
        onProgress: (Float) -> Unit
    ): UploadedFile {
        val payload = JSONObject()
            .put("secret", target.secret)
            .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("name", name)
            .put("mime", mime)
            .apply { if (target.folder.isNotBlank()) put("folder", target.folder) }
            .toString()
            .toByteArray()

        var hopUrl = URL(target.endpoint)
        var body: ByteArray? = payload
        var response: String? = null
        var code = 0
        var hops = 0

        while (hops < 5) {
            hops++
            val connection = (hopUrl.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 120_000
                if (body != null) {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                } else {
                    requestMethod = "GET"
                }
            }
            try {
                body?.let { data ->
                    // نوشتن تکه‌تکه تا درصد ارسال واقعی باشد، نه یک نوار بی‌خبر.
                    connection.setFixedLengthStreamingMode(data.size)
                    connection.outputStream.use { out ->
                        var sent = 0
                        while (sent < data.size) {
                            val chunk = minOf(CHUNK, data.size - sent)
                            out.write(data, sent, chunk)
                            out.flush()
                            sent += chunk
                            onProgress((sent.toFloat() / data.size).coerceIn(0f, 1f))
                        }
                    }
                }
                code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: error("پاسخ سرور ناقص بود")
                    hopUrl = URL(location)
                    body = null
                    continue
                }
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                response = stream?.bufferedReader()?.use(BufferedReader::readText)
            } finally {
                connection.disconnect()
            }
            break
        }

        if (code !in 200..299) error("آپلود فایل ناموفق بود ($code)")
        val json = JSONObject(response ?: error("پاسخ خالی بود"))
        if (!json.optBoolean("ok")) {
            val reason = json.optString("error")
            when {
                reason == "unauthorized" -> throw BridgeUnauthorized()
                reason == "file too large" -> error(TOO_LARGE)
                reason.isBlank() -> error("سرور فایل را قبول نکرد")
                else -> error(reason)
            }
        }

        val id = json.optString("id").takeIf { it.isNotBlank() }
        // Older bridge versions answer with an image CDN link only; the same id opens as a
        // normal Drive download link, so files keep working after an app update.
        val url = json.optString("url").takeIf { it.isNotBlank() }?.let(::asDownloadLink)
            ?: id?.let { DRIVE_DOWNLOAD + it }
            ?: error("لینک فایل برنگشت")
        val image = json.optString("imageUrl").takeIf { it.isNotBlank() }
            ?: id?.let { IMAGE_CDN + it + "=w1200" }

        return UploadedFile(url = url, imageUrl = image)
    }

    /** lh3 links point at the image CDN; the id inside them also works as a download link. */
    private fun asDownloadLink(link: String): String {
        val marker = "googleusercontent.com/d/"
        val at = link.indexOf(marker)
        if (at < 0) return link
        val id = link.substring(at + marker.length).substringBefore('=').substringBefore('/')
        return if (id.isBlank()) link else DRIVE_DOWNLOAD + id
    }

    /** رمز مشترک پل با رمز ذخیره‌شده در پنل یکی نیست. */
    private class BridgeUnauthorized : Exception("unauthorized")
}
