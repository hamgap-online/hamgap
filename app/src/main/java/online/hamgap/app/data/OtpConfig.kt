package online.hamgap.app.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * آدرس و توکن سرویس کد یک‌بارمصرف (OTP).
 *
 * قبلاً هر دو داخل `OtpApi` هاردکد بودند، یعنی هر بار که توکن عوض می‌شد یک نسخه‌ی
 * تازه از اپ لازم بود. حالا مدیر در پنل مدیریت سند `otp_config/active` را می‌نویسد
 * و اپ همان لحظه (بدون آپدیت) مقدار تازه را برمی‌دارد:
 *
 * ```
 * otp_config/active { baseUrl: "https://…/api/public/otp", apiKey: "…", updatedAt: ts }
 * ```
 *
 * `baseUrl` پایه است، نه آدرس کامل: [OtpApi] خودش `send` یا `verify` را به آخرش
 * اضافه می‌کند. اگر کسی اشتباهاً آدرس کامل (با `/send` یا `/verify` در آخر) را
 * ذخیره کند، [sanitizeBase] همان را به پایه برمی‌گرداند.
 *
 * اگر مقدار Firestore رد شود (۴۰۱ یا ۴۰۳) یا سند خالی باشد، مقدارهای داخلی
 * [fallback] به کار می‌آیند؛ پس یک سند اشتباه ورود با شماره را نمی‌خواباند.
 *
 * خواندن این سند آزاد است چون صفحه‌ی ورود پیش از احراز هویت اجرا می‌شود و کاربر
 * هنوز توکن Firebase ندارد. مقدار توکن از قبل داخل خود APK هم بود، پس این قاعده
 * سطح دسترسی را بدتر نمی‌کند؛ فقط چرخش توکن را بدون انتشار نسخه ممکن می‌سازد.
 */
object OtpConfig {

    const val COLLECTION = "otp_config"
    const val DOCUMENT = "active"

    /** مقدارهای داخلی؛ آخرین شانس درخواست وقتی مقدار Firestore پذیرفته نشود. */
    const val DEFAULT_BASE = "https://minibot-server-3.onrender.com/api/public/otp"
    const val DEFAULT_KEY = "mb_live_baa9ab568f862874241a91c1dc9823f217159162a0ca5b7b"

    private const val CACHE_MS = 60_000L

    data class Value(val base: String, val apiKey: String)

    /** مقدار داخلی اپ؛ همیشه در دسترس است. */
    val fallback: Value get() = Value(DEFAULT_BASE, DEFAULT_KEY)

    @Volatile
    private var cached: Value? = null

    @Volatile
    private var cachedAt = 0L

    /** مقدار فعال؛ یک دقیقه کش می‌شود و در خطا آخرین مقدار شناخته‌شده برمی‌گردد. */
    suspend fun current(force: Boolean = false): Value {
        val now = System.currentTimeMillis()
        val hit = cached
        if (!force && hit != null && now - cachedAt < CACHE_MS) return hit

        val fresh = runCatching { fetch() }.getOrNull()
        if (fresh != null) {
            cached = fresh
            cachedAt = now
            return fresh
        }
        return hit ?: fallback
    }

    /** کش را دور می‌ریزد تا درخواست بعدی مقدار تازه را بخواند (مثلاً بعد از ۴۰۱). */
    fun forget() {
        cached = null
        cachedAt = 0L
    }

    /**
     * آدرس را به پایه برمی‌گرداند: اسلش آخر و `send` یا `verify` انتهایی حذف می‌شود،
     * چون [OtpApi] خودش این دو را به آخر آدرس می‌گذارد. آدرس ناامن یا خالی، مقدار
     * داخلی را برمی‌گرداند.
     */
    fun sanitizeBase(raw: String): String {
        var base = raw.trim().trimEnd('/')
        base = base.removeSuffix("/send").removeSuffix("/verify").trimEnd('/')
        return if (base.startsWith("https://")) base else DEFAULT_BASE
    }

    private suspend fun fetch(): Value? {
        val snapshot = FirebaseFirestore.getInstance()
            .collection(COLLECTION)
            .document(DOCUMENT)
            .get()
            .await()
        if (!snapshot.exists()) return null

        val key = snapshot.getString("apiKey").orEmpty().trim()
        if (key.isBlank()) return null

        return Value(sanitizeBase(snapshot.getString("baseUrl").orEmpty()), key)
    }
}
