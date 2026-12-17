package online.hamgap.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    /** Optional family name. displayName already contains "first last", this only lets the edit page split it again. */
    val lastName: String = "",
    /** Public handle shown as @username; chosen by the person on the first entry. */
    val username: String = "",
    val bio: String = "",
    val photoUrl: String? = null,
    val lastSeen: Date? = null,
    val hideLastSeen: Boolean = false,
    /** تیک آبی؛ فقط از اپ مدیریت تنظیم می‌شود. */
    val verified: Boolean = false,
    /** مسدودشده از اپ مدیریت؛ اپ پیام‌رسان برایش فقط صفحه‌ی «حساب مسدود» را نشان می‌دهد. */
    val banned: Boolean = false,
    /** گروه و کانال‌های پیش‌فرض یک‌بار به حساب اضافه شده‌اند؛ اگر کاربر خودش بیرون
     *  بیاید دیگر دوباره اضافه نمی‌شود. */
    val defaultsJoined: Boolean = false
) {
    /** A name and a @username are required before the app opens for the first time. */
    val needsOnboarding: Boolean
        get() = displayName.isBlank() || username.isBlank()

    /** Online means the heartbeat was seen in the last three minutes. */
    val isOnline: Boolean
        get() = !hideLastSeen && lastSeen != null &&
            System.currentTimeMillis() - lastSeen.time < ONLINE_WINDOW_MS

    companion object {
        const val ONLINE_WINDOW_MS = 3 * 60 * 1000L
    }
}

/**
 * نوع گفت‌وگو، همان رشته‌ای که در سند chats ذخیره می‌شود.
 *
 * دونفره همان چیزی است که از اول بود؛ گروه و کانال بعداً اضافه شدند و هر سه در
 * یک مجموعه می‌مانند تا فهرست گفت‌وگوها یک کوئری و یک ردیف داشته باشد.
 */
object ChatKind {
    const val DIRECT = "direct"
    const val GROUP = "group"
    const val CHANNEL = "channel"
}

/**
 * قاعده‌ی لینک عمومی گروه و کانال: ۵ تا ۳۲ نویسه از حروف کوچک انگلیسی، رقم و
 * زیرخط. لینک مال خود هم‌گپ است، نه تلگرام: کاربر می‌تواند لینک کامل
 * `hamgap.online/…` را هم بچسباند؛ [normalize] پیشوندها را برمی‌دارد.
 */
object ChatLinks {
    const val MIN = 5
    const val MAX = 32
    const val PREFIX = "h.me/"

    private val ALLOWED = Regex("^[a-z0-9_]+$")

    fun normalize(raw: String): String {
        var value = raw.trim().lowercase()
        value = value.removePrefix("https://").removePrefix("http://")
        value = value.removePrefix("www.").removePrefix(PREFIX)
        return value.removePrefix("@")
    }

    fun isValid(link: String): Boolean =
        link.length in MIN..MAX && ALLOWED.matches(link)
}

/**
 * سند chats/{chatId}: کی‌ها عضو هستند، چه نوع گفت‌وگویی است و اگر گروه یا کانال
 * است نام و توضیح و مدیرهایش چیست.
 */
data class ChatInfo(
    val chatId: String = "",
    val type: String = ChatKind.DIRECT,
    val title: String = "",
    val description: String = "",
    /** عکس گروه یا کانال؛ آدرسی که مدیر در فضای فایل آپلود کرده است. */
    val photoUrl: String? = null,
    /** لینک عمومی بدون پیشوند؛ با آن می‌شود گروه یا کانال را از بیرون باز کرد. */
    val link: String = "",
    /** تیک آبی؛ فقط از اپ مدیریت تنظیم می‌شود. */
    val verified: Boolean = false,
    val ownerId: String = "",
    val adminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList()
) {
    val isDirect: Boolean get() = type == ChatKind.DIRECT
    val isGroup: Boolean get() = type == ChatKind.GROUP
    val isChannel: Boolean get() = type == ChatKind.CHANNEL

    /** گروه و کانال هر دو نام دارند؛ گفت‌وگوی دونفره نام مخاطب را از پروفایل می‌گیرد. */
    val isMany: Boolean get() = !isDirect

    /** در کانال فقط سازنده و مدیرها می‌نویسند؛ در گروه و دونفره همه. */
    fun canPost(uid: String?): Boolean = when {
        uid.isNullOrBlank() -> false
        isChannel -> uid == ownerId || adminIds.contains(uid)
        else -> memberIds.contains(uid)
    }
}

/** One row of the chat list. Lives in users/{uid}/chats/{chatId}. */
/** مقصد یک لینک عمومی؛ برای باز کردن لینک از بیرون اپ. */
data class LinkTarget(
    val chatId: String,
    val type: String,
    val title: String,
    /** خود لینک؛ برای جست‌وجو و باز کردن دوباره لازم است. */
    val link: String = "",
    val memberCount: Int,
    /** کاربر از قبل عضو است؟ اگر نه، صفحه‌ی پیش‌نمایش و «عضویت» می‌آید. */
    val joined: Boolean,
    val photoUrl: String? = null,
    val verified: Boolean = false
)

data class ChatSummary(
    val chatId: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val lastText: String = "",
    val lastSenderId: String = "",
    /** نام فرستنده‌ی آخرین پیام؛ در گروه و کانال بالای پیش‌نمایش نشان داده می‌شود. */
    val lastSenderName: String = "",
    val unread: Int = 0,
    val updatedAt: Date? = null,
    /** direct / group / channel؛ ردیف‌های قدیمی که این فیلد را ندارند دونفره‌اند. */
    val chatType: String = ChatKind.DIRECT,
    /** نام گروه یا کانال. برای گفت‌وگوی دونفره خالی است. */
    val title: String = "",
    /** عکس گروه یا کانال؛ برای دونفره خالی است و عکس مخاطب جایش می‌آید. */
    val photoUrl: String? = null,
    val memberCount: Int = 0
) {
    val isMany: Boolean get() = chatType != ChatKind.DIRECT
    val isChannel: Boolean get() = chatType == ChatKind.CHANNEL

    /** نامی که در فهرست گفت‌وگوها دیده می‌شود. */
    val displayName: String get() = if (isMany) title.ifBlank { peerName } else peerName
}

data class Message(
    val id: String = "",
    val senderId: String = "",
    /** نام فرستنده در لحظه‌ی ارسال؛ در گروه بالای حباب نشان داده می‌شود. */
    val senderName: String = "",
    val text: String = "",
    val type: String = TYPE_TEXT,
    val imageUrl: String? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    /** Any other attachment: the link plus enough info to draw a file card. */
    val fileUrl: String? = null,
    val fileName: String = "",
    val fileSize: Long = 0L,
    val mime: String = "",
    /** Voice notes: length in milliseconds and a short list of bar heights (0..100). */
    val durationMs: Long = 0L,
    val waveform: List<Int> = emptyList(),
    /** پیام تماس: answered / no_answer / declined. خالی یعنی پیام معمولی است. */
    val callStatus: String = "",
    val createdAt: Date? = null,
    val pending: Boolean = false,
    /** فقط روی گوشی: درصد ارسال پیام در حال آپلود (۰ تا ۱). */
    val progress: Float = 0f,
    /** فقط روی گوشی: ارسال شکست خورد و با یک ضربه دوباره تلاش می‌شود. */
    val failed: Boolean = false
) {
    val isImage: Boolean
        get() = type == TYPE_IMAGE && !imageUrl.isNullOrBlank()

    /** A recorded voice note, new (type=voice) or an older one sent as an m4a file. */
    val isVoice: Boolean
        get() = !fileUrl.isNullOrBlank() && (
            type == TYPE_VOICE ||
                (type == TYPE_FILE && (mime.startsWith("audio/") || fileName.startsWith("voice-")))
            )

    val isFile: Boolean
        get() = type == TYPE_FILE && !fileUrl.isNullOrBlank() && !isVoice

    /** یک ردیف تماس در گفت‌وگو؛ مثل واتساپ وسط چت می‌نشیند. */
    val isCall: Boolean
        get() = type == TYPE_CALL

    /** ویدیوی فرستاده‌شده از گالری؛ داخل خود اپ پخش می‌شود. */
    val isVideo: Boolean
        get() = type == TYPE_VIDEO && !fileUrl.isNullOrBlank()

    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_IMAGE = "image"
        const val TYPE_FILE = "file"
        const val TYPE_VOICE = "voice"
        const val TYPE_CALL = "call"
        const val TYPE_VIDEO = "video"

        /** وضعیت‌های تماس که در پیام ذخیره می‌شوند. */
        const val CALL_ANSWERED = "answered"
        const val CALL_NO_ANSWER = "no_answer"
        const val CALL_DECLINED = "declined"
    }
}

/** State of a list screen: never throws, always carries a message for the UI. */
data class ListState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null
)

fun DocumentSnapshot.toUserProfile(): UserProfile = UserProfile(
    uid = id,
    displayName = getString("displayName").orEmpty(),
    lastName = getString("lastName").orEmpty(),
    username = getString("username").orEmpty(),
    bio = getString("bio").orEmpty(),
    photoUrl = getString("photoUrl")?.takeIf { it.isNotBlank() },
    lastSeen = getTimestamp("lastSeen")?.toDate(),
    hideLastSeen = getBoolean("hideLastSeen") ?: false,
    verified = getBoolean("verified") ?: false,
    banned = getBoolean("banned") ?: false,
    defaultsJoined = getBoolean("defaultsJoined") ?: false
)

fun DocumentSnapshot.toChatSummary(): ChatSummary = ChatSummary(
    chatId = getString("chatId") ?: id,
    peerUid = getString("peerUid").orEmpty(),
    peerName = getString("peerName").orEmpty(),
    lastText = getString("lastText").orEmpty(),
    lastSenderId = getString("lastSenderId").orEmpty(),
    lastSenderName = getString("lastSenderName").orEmpty(),
    unread = (getLong("unread") ?: 0L).toInt().coerceAtLeast(0),
    updatedAt = getTimestamp("updatedAt")?.toDate(),
    chatType = getString("chatType") ?: ChatKind.DIRECT,
    title = getString("title").orEmpty(),
    photoUrl = getString("photoUrl")?.takeIf { it.isNotBlank() },
    memberCount = (getLong("memberCount") ?: 0L).toInt()
)

fun DocumentSnapshot.toChatInfo(): ChatInfo = ChatInfo(
    chatId = id,
    type = getString("type") ?: ChatKind.DIRECT,
    title = getString("title").orEmpty(),
    description = getString("description").orEmpty(),
    photoUrl = getString("photoUrl")?.takeIf { it.isNotBlank() },
    link = getString("link").orEmpty(),
    verified = getBoolean("verified") ?: false,
    ownerId = getString("ownerId").orEmpty(),
    adminIds = (get("adminIds") as? List<*>)
        ?.mapNotNull { it as? String }
        .orEmpty(),
    memberIds = (get("memberIds") as? List<*>)
        ?.mapNotNull { it as? String }
        .orEmpty()
)

fun DocumentSnapshot.toMessage(): Message = Message(
    id = id,
    senderId = getString("senderId").orEmpty(),
    senderName = getString("senderName").orEmpty(),
    text = getString("text").orEmpty(),
    type = getString("type") ?: Message.TYPE_TEXT,
    imageUrl = getString("imageUrl"),
    imageWidth = (getLong("imageWidth") ?: 0L).toInt(),
    imageHeight = (getLong("imageHeight") ?: 0L).toInt(),
    fileUrl = getString("fileUrl"),
    fileName = getString("fileName").orEmpty(),
    fileSize = getLong("fileSize") ?: 0L,
    mime = getString("mime").orEmpty(),
    durationMs = getLong("durationMs") ?: 0L,
    callStatus = getString("callStatus").orEmpty(),
    waveform = (get("waveform") as? List<*>)
        ?.mapNotNull { (it as? Number)?.toInt() }
        .orEmpty(),
    createdAt = getTimestamp("createdAt")?.toDate(),
    pending = metadata.hasPendingWrites()
)

/** chats/{chatId}.lastRead is a map uid -> Timestamp. */
fun DocumentSnapshot.readMarks(): Map<String, Date> {
    val raw = get("lastRead") as? Map<*, *> ?: return emptyMap()
    val out = HashMap<String, Date>()
    for ((key, value) in raw) {
        if (key is String && value is Timestamp) out[key] = value.toDate()
    }
    return out
}
