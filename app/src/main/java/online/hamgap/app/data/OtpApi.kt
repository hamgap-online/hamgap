package online.hamgap.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * کلاینت کد یک‌بارمصرف واتساپ (نسخه بتا).
 *
 * آدرس و کلید از [OtpConfig] می‌آید، یعنی از سند `otp_config/active` در Firestore؛
 * پس مدیر می‌تواند توکن را هر وقت عوض کرد همان لحظه، بدون آپدیت اپ، اعمال شود.
 * اگر آن سند نبود، مقدارهای داخلی [OtpConfig] استفاده می‌شوند.
 *
 * یادآوری امنیتی: هر کسی که APK را باز کند می‌تواند کلید را بردارد. برای نسخه نهایی
 * بهتر است این دو درخواست روی سرور خودمان انجام شود؛ بقیه‌ی کد تغییری لازم ندارد
 * چون فقط [send] و [verify] با شبکه حرف می‌زنند.
 */
object OtpApi {

    private const val STATUS = "__status"
    private const val NO_CONNECTION = "ارتباط با سرور کد برقرار نشد. اینترنت را بررسی کن."

    /** شماره را به شکل مورد انتظار سرور درمی‌آورد: فقط رقم، بدون ۰۰ و بدون صفر اول. */
    fun normalizePhone(raw: String): String {
        var digits = raw.filter { it in '0'..'9' }
        if (digits.startsWith("00")) digits = digits.drop(2)
        return digits.trimStart('0')
    }

    /** شماره‌ای که سرور می‌پذیرد بین ۸ تا ۱۵ رقم است. */
    fun looksLikePhone(raw: String): Boolean = normalizePhone(raw).length in 8..15

    /** کد را می‌فرستد و ثانیه‌های اعتبار کد را برمی‌گرداند. */
    suspend fun send(phone: String): Result<Int> = runCatching {
        val answer = post("send", JSONObject().put("phone", normalizePhone(phone)))
        if (!answer.optBoolean("sent")) throw IllegalStateException(message(answer))
        answer.optInt("expiresIn", 180)
    }

    /**
     * کد را بررسی می‌کند. سرور برای کد نادرست هم HTTP 200 برمی‌گرداند، پس همیشه
     * فیلد verified خوانده می‌شود و نه موفق بودن درخواست. وقتی خودِ کد رد شود
     * [WrongCodeException] بالا می‌آید تا صفحه بداند خانه‌ها را خالی کند؛ خطای شبکه،
     * شلوغی سرور و «کمی صبر کن» این نشانه را نمی‌سازند و کد نوشته‌شده را نگه می‌دارند.
     */
    suspend fun verify(phone: String, code: String): Result<Unit> = runCatching {
        val answer = post(
            "verify",
            JSONObject().put("phone", normalizePhone(phone)).put("code", code.filter { it in '0'..'9' })
        )
        if (!answer.optBoolean("verified")) {
            val text = message(answer)
            val status = answer.optInt(STATUS, 0)
            val rejected = status in 200..499 && status != 429
            if (rejected) throw WrongCodeException(text)
            throw IllegalStateException(text)
        }
    }

    /** کد از نظر سرور نادرست است؛ تنها حالتی که صفحه باید خانه‌های کد را خالی کند. */
    class WrongCodeException(message: String) : IllegalStateException(message)

    /** پیام فارسی سرور را برمی‌گرداند؛ فقط وقتی سرور چیزی نگفته باشد خودمان می‌سازیم. */
    private fun message(answer: JSONObject): String {
        val status = answer.optInt(STATUS, 0)
        val retryAfter = answer.optInt("retryAfter", 0)
        if (status == 429 && retryAfter > 0) return "کمی صبر کن؛ $retryAfter ثانیه دیگر دوباره تلاش کن"
        val text = answer.optString("error").trim()
        return when {
            text.isNotEmpty() -> text
            status == 0 -> NO_CONNECTION
            status >= 500 -> "سرور کد در دسترس نیست، کمی بعد دوباره تلاش کن"
            else -> "خطای سرور (کد $status)"
        }
    }

    /**
     * اگر سرور کلید را رد کند (۴۰۱ یا ۴۰۳) کش [OtpConfig] دور ریخته می‌شود و یک بار
     * دیگر با مقدار تازه‌ی Firestore تلاش می‌شود؛ پس چرخش توکن حتی وسط کار هم
     * بدون بستن اپ اثر می‌کند.
     */
    private suspend fun post(path: String, body: JSONObject): JSONObject {
        val first = postOnce(path, body)
        val status = first.optInt(STATUS, 0)
        if (status == 401 || status == 403) {
            OtpConfig.forget()
            return postOnce(path, body)
        }
        return first
    }

    private suspend fun postOnce(path: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val config = OtpConfig.current()
        val connection = try {
            (URL(config.base + "/" + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                // سرور روی پلن رایگان است و بعد از بیکاری چند ثانیه دیر جواب می‌دهد.
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-api-key", config.apiKey)
            }
        } catch (error: IOException) {
            throw IllegalStateException(NO_CONNECTION)
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            runCatching { JSONObject(text) }.getOrElse { JSONObject() }.put(STATUS, status)
        } catch (error: IOException) {
            throw IllegalStateException(NO_CONNECTION)
        } finally {
            connection.disconnect()
        }
    }
}
