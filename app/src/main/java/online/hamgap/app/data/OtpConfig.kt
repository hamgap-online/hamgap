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
 * تا وقتی مدیر چیزی ننوشته باشد، همان مقدارهای داخلی اپ استفاده می‌شوند؛ پس
 * ورود با شماره هیچ‌وقت به‌خاطر خالی بودن این سند نمی‌خوابد.
 *
 * خواندن این سند آزاد است چون صفحه‌ی ورود پیش از احراز هویت اجرا می‌شود و کاربر
 * هنوز توکن Firebase ندارد. مقدار توکن از قبل داخل خود APK هم بود، پس این قاعده
 * سطح دسترسی را بدتر نمی‌کند؛ فقط چرخش توکن را بدون انتشار نسخه ممکن می‌سازد.
 */
object OtpConfig {

    const val COLLECTION = "otp_config"
    const val DOCUMENT = "active"

    /** مقدارهای داخلی؛ همان‌هایی که تا امروز در اپ بود. */
    const val DEFAULT_BASE = "https://minibot-server-3.onrender.com/api/public/otp"
    const val DEFAULT_KEY = "mb_live_66b860db96ea87d6c8981fa91c1287c69ad7b73223b56b9f"

    private const val CACHE_MS = 60_000L

    data class Value(val base: String, val apiKey: String)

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
        return hit ?: Value(DEFAULT_BASE, DEFAULT_KEY)
    }

    /** کش را دور می‌ریزد تا درخواست بعدی مقدار تازه را بخواند (مثلاً بعد از ۴۰۱). */
    fun forget() {
        cached = null
        cachedAt = 0L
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

        val base = snapshot.getString("baseUrl").orEmpty().trim()
        val safeBase = if (base.startsWith("https://")) base.trimEnd('/') else DEFAULT_BASE
        return Value(safeBase, key)
    }
}
