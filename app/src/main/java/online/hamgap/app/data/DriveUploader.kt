package online.hamgap.app.data

import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Uploads a compressed photo to the owner's Google Drive through a tiny Apps Script
 * bridge (apps-script/Code.gs). Only the returned public link is kept in Firestore.
 *
 * Apps Script answers a POST with a 302 to an echo URL, so the redirect is followed
 * manually with a GET; a plain redirect handler would drop the request body.
 */
object DriveUploader {

    private const val ENDPOINT =
        "https://script.google.com/macros/s/AKfycbz0Ozg3Tue_CMeYAWCd2isCJFsoryj3t0Osb-sTWxg9FR5DA14Oiil1SamWQngrKhvw/exec"

    // Shared secret of the bridge. Rotate it in the script and here together.
    private const val SECRET = "HG-7xP9mQ2vL8kR4wN6zT1aB5cY3uF0jD8"

    fun isConfigured(): Boolean = ENDPOINT.startsWith("https://")

    fun upload(jpeg: ByteArray): Result<String> = runCatching {
        check(isConfigured()) { "فضای عکس هنوز وصل نشده است" }
        val payload = JSONObject()
            .put("secret", SECRET)
            .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
            .put("name", "hamgap-" + System.currentTimeMillis())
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
                readTimeout = 60_000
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

        if (code !in 200..299) error("آپلود عکس ناموفق بود ($code)")
        val json = JSONObject(response ?: error("پاسخ خالی بود"))
        if (!json.optBoolean("ok")) {
            error(json.optString("error", "سرور عکس را قبول نکرد"))
        }
        json.getString("url")
    }
}
