package online.hamgap.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date

/**
 * یک پیوست که هنوز ارسال نشده است و روی حافظه‌ی خود اپ نگه داشته می‌شود.
 *
 * چرا روی حافظه و نه فقط در حافظه‌ی برنامه: کارت «در حال ارسال» در چت از یک لیست
 * موقت در ViewModel می‌آمد، پس با خروج از چت (یا بستن اپ) پاک می‌شد و فایلِ نرفته
 * برای همیشه گم می‌شد. حالا خودِ بایت‌های فایل و مشخصاتش اینجا می‌مانند و دفعه‌ی
 * بعد که چت باز شود یا اینترنت برگردد، همان فایل دوباره فرستاده می‌شود.
 *
 * [bytesFile] نسخه‌ی ذخیره‌شده‌ی فایل است؛ همان را هم کارت چت نشان می‌دهد، پس عکس
 * بعد از بازگشت هم دیده می‌شود حتی اگر دسترسی به فایل اصلی گالری از دست رفته باشد.
 */
data class OutboxItem(
    val localId: String,
    val chatId: String,
    val peerUid: String,
    val peerName: String,
    val senderId: String,
    val type: String,
    val fileName: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val waveform: List<Int>,
    val size: Long,
    val createdAt: Long,
    val bytesFile: String
) {
    /** آدرسی که Coil می‌تواند همان نسخه‌ی ذخیره‌شده را از آن نشان دهد. */
    val localUri: String get() = "file://" + bytesFile

    /** کارت موقت چت برای همین پیوست. */
    fun toMessage(): Message = Message(
        id = localId,
        senderId = senderId,
        type = type,
        imageUrl = if (type == Message.TYPE_IMAGE) localUri else null,
        imageWidth = width,
        imageHeight = height,
        fileUrl = if (type == Message.TYPE_IMAGE) null else localUri,
        fileName = fileName,
        fileSize = size,
        mime = mime,
        durationMs = durationMs,
        waveform = waveform,
        createdAt = Date(createdAt),
        pending = true,
        // تا کاربر دکمه‌ی تلاش مجدد را ببیند؛ اگر اینترنت هست، خودکار دوباره می‌رود.
        failed = true
    )

    fun toJson(): JSONObject = JSONObject()
        .put("localId", localId)
        .put("chatId", chatId)
        .put("peerUid", peerUid)
        .put("peerName", peerName)
        .put("senderId", senderId)
        .put("type", type)
        .put("fileName", fileName)
        .put("mime", mime)
        .put("width", width)
        .put("height", height)
        .put("durationMs", durationMs)
        .put("waveform", JSONArray(waveform))
        .put("size", size)
        .put("createdAt", createdAt)
        .put("bytesFile", bytesFile)

    companion object {
        fun from(json: JSONObject): OutboxItem? {
            val id = json.optString("localId").takeIf { it.isNotBlank() } ?: return null
            val file = json.optString("bytesFile").takeIf { it.isNotBlank() } ?: return null
            val wave = json.optJSONArray("waveform")
            val waveform = ArrayList<Int>(wave?.length() ?: 0)
            for (i in 0 until (wave?.length() ?: 0)) waveform.add(wave!!.optInt(i))
            return OutboxItem(
                localId = id,
                chatId = json.optString("chatId"),
                peerUid = json.optString("peerUid"),
                peerName = json.optString("peerName"),
                senderId = json.optString("senderId"),
                type = json.optString("type", Message.TYPE_FILE),
                fileName = json.optString("fileName"),
                mime = json.optString("mime", "application/octet-stream"),
                width = json.optInt("width"),
                height = json.optInt("height"),
                durationMs = json.optLong("durationMs"),
                waveform = waveform,
                size = json.optLong("size"),
                createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                bytesFile = file
            )
        }
    }
}

/**
 * صف ارسال روی حافظه‌ی داخلی اپ: بایت‌های هر پیوست در `files/outbox/<id>.bin` و
 * فهرستشان در `files/outbox/index.json`. همه‌ی کارها از دیسک می‌خوانند و می‌نویسند،
 * پس از رشته‌ی IO صدا زده می‌شوند؛ نوشتن فهرست هم همگام است تا دو ارسال همزمان
 * فهرست را خراب نکنند.
 */
object Outbox {

    private const val DIR = "outbox"
    private const val INDEX = "index.json"

    /**
     * یک پیوست هم‌زمان فقط یک فرستنده دارد. چت باز و ارسال پس‌زمینه‌ی اپ هر دو از
     * همین نگهبان استفاده می‌کنند تا یک فایل دو بار نرود.
     */
    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())

    fun claim(localId: String): Boolean = inFlight.add(localId)

    fun release(localId: String) {
        inFlight.remove(localId)
    }

    private fun dir(context: Context): File =
        File(context.filesDir, DIR).apply { mkdirs() }

    private fun indexFile(context: Context): File = File(dir(context), INDEX)

    /** بایت‌ها را می‌نویسد و ردیفش را در فهرست ثبت می‌کند. */
    fun save(context: Context, item: OutboxItem, bytes: ByteArray): OutboxItem {
        val file = File(dir(context), item.localId + ".bin")
        file.writeBytes(bytes)
        val saved = item.copy(bytesFile = file.absolutePath)
        val rows = readIndex(context).filterNot { it.optString("localId") == saved.localId }
        writeIndex(context, rows + saved.toJson())
        return saved
    }

    /** پیوست‌های یک چت، قدیمی‌تر اول. */
    fun list(context: Context, chatId: String): List<OutboxItem> =
        readIndex(context)
            .mapNotNull { OutboxItem.from(it) }
            .filter { it.chatId == chatId }
            .filter { File(it.bytesFile).exists() }
            .sortedBy { it.createdAt }

    /** همه‌ی پیوست‌های مانده‌ی همه‌ی چت‌ها، برای ارسال در سطح اپ. */
    fun listAll(context: Context): List<OutboxItem> =
        readIndex(context)
            .mapNotNull { OutboxItem.from(it) }
            .filter { File(it.bytesFile).exists() }
            .sortedBy { it.createdAt }

    fun find(context: Context, localId: String): OutboxItem? =
        readIndex(context)
            .mapNotNull { OutboxItem.from(it) }
            .firstOrNull { it.localId == localId }
            ?.takeIf { File(it.bytesFile).exists() }

    /** بعد از ارسال موفق یا خطای برگشت‌ناپذیر، ردیف و فایلش می‌روند. */
    fun remove(context: Context, localId: String) {
        runCatching { File(dir(context), localId + ".bin").delete() }
        writeIndex(context, readIndex(context).filterNot { it.optString("localId") == localId })
    }

    /** خروج از حساب: هیچ پیوست نیمه‌کاره‌ای برای حساب بعدی نمی‌ماند. */
    fun clear(context: Context) {
        runCatching { dir(context).listFiles()?.forEach { it.delete() } }
    }

    @Synchronized
    private fun readIndex(context: Context): List<JSONObject> {
        val file = indexFile(context)
        if (!file.exists()) return emptyList()
        val text = runCatching { file.readText() }.getOrNull().orEmpty()
        if (text.isBlank()) return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    @Synchronized
    private fun writeIndex(context: Context, rows: List<JSONObject>) {
        val array = JSONArray()
        rows.forEach { array.put(it) }
        runCatching { indexFile(context).writeText(array.toString()) }
    }
}
