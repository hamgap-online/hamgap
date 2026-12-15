package online.hamgap.app.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * حسابی که فایل‌های تازه در آن ذخیره می‌شوند.
 *
 * مدیر در پنل مدیریت هر تعداد حساب Google Drive (هر کدام یک دیپلوی از
 * `apps-script/Code.gs`) ثبت می‌کند و یکی را فعال می‌کند. اپ پیام‌رسان فقط سند
 * `storage_config/active` را می‌خواند، پس عوض کردن حساب هیچ بیلد یا انتشار تازه‌ای
 * لازم ندارد: از آپلود بعدی، فایل‌ها در حساب تازه می‌روند و فایل‌های قبلی همان‌جا
 * که هستند می‌مانند.
 */
data class StorageTarget(
    val accountId: String,
    val name: String,
    val email: String,
    val endpoint: String,
    val secret: String,
    val folder: String
)

/**
 * خواندن حساب فعال از Firestore با یک کش کوتاه.
 *
 * هر آپلود یک خواندن تازه نمی‌زند؛ نتیجه یک دقیقه در حافظه می‌ماند. اگر خواندن
 * شکست بخورد، آخرین مقدار شناخته‌شده (حتی کهنه) برگردانده می‌شود تا آپلود
 * به‌خاطر قطعی شبکه‌ی Firestore نخوابد. وقتی پل جواب «unauthorized» بدهد،
 * `forget()` صدا زده می‌شود تا رمز تازه‌ی حساب همان لحظه خوانده شود.
 */
object StorageConfig {

    const val COLLECTION = "storage_config"
    const val DOCUMENT = "active"

    private const val CACHE_MS = 60_000L

    @Volatile
    private var cached: StorageTarget? = null

    @Volatile
    private var cachedAt = 0L

    /** حساب فعال؛ `null` یعنی مدیری چیزی تنظیم نکرده و پل پیش‌فرض اپ استفاده می‌شود. */
    suspend fun current(force: Boolean = false): StorageTarget? {
        val now = System.currentTimeMillis()
        val hit = cached
        if (!force && hit != null && now - cachedAt < CACHE_MS) return hit

        val fresh = runCatching { fetch() }.getOrNull()
        if (fresh != null) {
            cached = fresh
            cachedAt = now
            return fresh
        }
        return hit
    }

    /** کش را دور می‌ریزد تا آپلود بعدی مقدار تازه را بخواند. */
    fun forget() {
        cached = null
        cachedAt = 0L
    }

    private suspend fun fetch(): StorageTarget? {
        val snapshot = FirebaseFirestore.getInstance()
            .collection(COLLECTION)
            .document(DOCUMENT)
            .get()
            .await()
        if (!snapshot.exists()) return null

        val endpoint = snapshot.getString("endpoint").orEmpty().trim()
        val secret = snapshot.getString("secret").orEmpty().trim()
        if (!endpoint.startsWith("https://") || secret.isBlank()) return null

        return StorageTarget(
            accountId = snapshot.getString("accountId").orEmpty(),
            name = snapshot.getString("name").orEmpty(),
            email = snapshot.getString("email").orEmpty(),
            endpoint = endpoint,
            secret = secret,
            folder = snapshot.getString("folder").orEmpty()
        )
    }
}
