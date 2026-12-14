package online.hamgap.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** نسخه‌ی منتشرشده، همان سندی که ورک‌فلو بعد از هر بیلد می‌نویسد. */
data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val minSupportedVersionCode: Int
)

/**
 * خواندن آخرین نسخه از فایل `latest.json` مخزن عمومی انتشار.
 *
 * چرا مخزن عمومی و نه Firestore: مخزن خود اپ خصوصی است و لینک APK گیت‌هاب برای گوشی
 * کاربر قابل دانلود نیست. یک مخزن عمومی جدا هم فایل را می‌دهد و هم سند نسخه را، بدون
 * اینکه لازم باشد کلید سرویس Firebase در CI باشد.
 */
object UpdateRepository {

    private const val LATEST_URL =
        "https://raw.githubusercontent.com/hamgap-online/hamgap-releases/main/latest.json"

    /** از این تعداد نسخه عقب‌تر، آپدیت اجباری می‌شود. */
    const val MANDATORY_GAP = 5

    suspend fun latest(): Result<AppRelease> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(LATEST_URL + "?t=" + System.currentTimeMillis())
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 15000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    error("کد پاسخ " + connection.responseCode)
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                parse(body)
            } finally {
                connection.disconnect()
            }
        }
    }

    fun parse(body: String): AppRelease {
        val json = JSONObject(body)
        val code = json.optInt("versionCode", 0)
        if (code <= 0) error("سند نسخه ناقص است")
        val url = json.optString("apkUrl")
        if (!url.startsWith("https://")) error("لینک نسخه نامعتبر است")
        return AppRelease(
            versionCode = code,
            versionName = json.optString("versionName"),
            notes = json.optString("notes"),
            apkUrl = url,
            sha256 = json.optString("sha256").lowercase(),
            sizeBytes = json.optLong("sizeBytes", 0L),
            minSupportedVersionCode = json.optInt("minSupportedVersionCode", code - MANDATORY_GAP)
        )
    }

    /** اجباری است اگر زیر کمینه‌ی پشتیبانی باشیم یا از حد مجاز عقب‌تر. */
    fun isMandatory(release: AppRelease, currentVersionCode: Int): Boolean {
        if (currentVersionCode >= release.versionCode) return false
        return currentVersionCode < release.minSupportedVersionCode ||
            release.versionCode - currentVersionCode >= MANDATORY_GAP
    }
}
