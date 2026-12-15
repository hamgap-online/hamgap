package online.hamgap.app.data

import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/** What the bridge answers: a link for any file, plus an image link when it is a photo. */
class UploadedFile(val url: String, val imageUrl: String?)

/**
 * Uploads a photo or any other file to the owner's Google Drive through a tiny Apps Script
 * bridge (apps-script/Code.gs). Only the returned public link is kept in Firestore.
 *
 * Apps Script answers a POST with a 302 to an echo URL, so the redirect is followed
 * manually with a GET; a plain redirect handler would drop the request body.
 */
object DriveUploader {

    private const val ENDPOINT =
        "https://script.google.com/macros/s/AKfycbwEtpGKXLsoJSYQFuxe7ln9NsoKNNoyKmnMIoBRziYO4rZZfbJcZ0fhHbENrzm29NRUlg/exec"

    // Shared secret of the bridge. Rotate it in the script and here together.
    private const val SECRET = "HG-7xP9mQ2vL8kR4wN6zT1aB5cY3uF0jD8"

    /** The bridge refuses a base64 body over 8 MB, so a real file can be at most ~6 MB. */
    const val MAX_BYTES = 6L * 1024 * 1024
    const val TOO_LARGE = "فایل بزرگ‌تر از ۶ مگابایت است"

    private const val DRIVE_DOWNLOAD = "https://drive.google.com/uc?export=download&id="
    private const val IMAGE_CDN = "https://lh3.googleusercontent.com/d/"

    fun isConfigured(): Boolean = ENDPOINT.startsWith("https://")

    /** Sends the bytes with their real name and type so Drive keeps the extension. */
    fun upload(bytes: ByteArray, name: String, mime: String): Result<UploadedFile> = runCatching {
        check(isConfigured()) { "فضای فایل هنوز وصل نشده است" }
        if (bytes.size > MAX_BYTES) error(TOO_LARGE)
        val payload = JSONObject()
            .put("secret", SECRET)
            .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("name", name)
            .put("mime", mime)
            .toString()
            .toByteArray()

        var target = URL(ENDPOINT)
        var body: ByteArray? = payload
        var response: String? = null
        var code = 0
        var hops = 0

        while (hops < 5) {
            hops++
            val connection = (target.openConnection() as HttpURLConnection).apply {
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
                body?.let { data -> connection.outputStream.use { it.write(data) } }
                code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: error("پاسخ سرور ناقص بود")
                    target = URL(location)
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
            error(
                when {
                    reason == "unauthorized" -> "پل فایل اجازه نداد (رمز مشترک یکی نیست)"
                    reason == "file too large" -> TOO_LARGE
                    reason.isBlank() -> "سرور فایل را قبول نکرد"
                    else -> reason
                }
            )
        }

        val id = json.optString("id").takeIf { it.isNotBlank() }
        // Older bridge versions answer with an image CDN link only; the same id opens as a
        // normal Drive download link, so files keep working after an app update.
        val url = json.optString("url").takeIf { it.isNotBlank() }?.let(::asDownloadLink)
            ?: id?.let { DRIVE_DOWNLOAD + it }
            ?: error("لینک فایل برنگشت")
        val image = json.optString("imageUrl").takeIf { it.isNotBlank() }
            ?: id?.let { IMAGE_CDN + it + "=w1200" }

        UploadedFile(url = url, imageUrl = image)
    }

    /** lh3 links point at the image CDN; the id inside them also works as a download link. */
    private fun asDownloadLink(link: String): String {
        val marker = "googleusercontent.com/d/"
        val at = link.indexOf(marker)
        if (at < 0) return link
        val id = link.substring(at + marker.length).substringBefore('=').substringBefore('/')
        return if (id.isBlank()) link else DRIVE_DOWNLOAD + id
    }
}
