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
    val verified: Boolean = false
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

/** One row of the chat list. Lives in users/{uid}/chats/{chatId}. */
data class ChatSummary(
    val chatId: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val lastText: String = "",
    val lastSenderId: String = "",
    val unread: Int = 0,
    val updatedAt: Date? = null,
    /** فقط برای گروه: عکس گروه که روی ردیف هر عضو می‌نشیند. */
    val photoUrl: String? = null,
    /** فقط برای گروه: تیک آبی گروه، همان که پنل مدیریت می‌دهد. */
    val verified: Boolean = false
) {
    val isGroup: Boolean get() = isGroupId(chatId)
}

/** شناسه‌ی گروه‌ها همیشه با این پیشوند شروع می‌شود؛ شناسه‌ی گفت‌وگوی دو نفره هیچ‌وقت. */
const val GROUP_PREFIX = "g_"

fun isGroupId(chatId: String) = chatId.startsWith(GROUP_PREFIX)

/**
 * اختیارات اعضای عادی گروه. سازنده‌ی گروه همیشه همه‌چیز را می‌تواند؛ این‌ها فقط برای
 * بقیه‌ی اعضا حساب می‌شوند. مقدار پیش‌فرض همه «مجاز» است تا گروه‌های قدیمی مثل قبل کار کنند.
 */
data class GroupPerms(
    val sendText: Boolean = true,
    val sendMedia: Boolean = true,
    val addUsers: Boolean = true,
    val pinMessages: Boolean = true,
    val changeInfo: Boolean = false
) {
    fun toMap(): Map<String, Boolean> = mapOf(
        "sendText" to sendText,
        "sendMedia" to sendMedia,
        "addUsers" to addUsers,
        "pinMessages" to pinMessages,
        "changeInfo" to changeInfo
    )

    companion object {
        fun from(map: Map<*, *>?): GroupPerms {
            if (map == null) return GroupPerms()
            fun flag(key: String, default: Boolean) = (map[key] as? Boolean) ?: default
            return GroupPerms(
                sendText = flag("sendText", true),
                sendMedia = flag("sendMedia", true),
                addUsers = flag("addUsers", true),
                pinMessages = flag("pinMessages", true),
                changeInfo = flag("changeInfo", false)
            )
        }
    }
}

/** نام، اعضا، سازنده، عکس، توضیحات و اختیارات یک گروه. */
data class GroupInfo(
    val name: String,
    val members: List<String>,
    /** سازنده‌ی گروه؛ همان «مالک» که قلم ویرایش را می‌بیند. */
    val createdBy: String = "",
    val photoUrl: String? = null,
    val description: String = "",
    val perms: GroupPerms = GroupPerms(),
    /** تیک آبی گروه؛ فقط پنل مدیریت می‌دهد یا می‌گیرد. */
    val verified: Boolean = false,
    /** نام عمومی گروه برای لینک hamgap.online/نام؛ خالی یعنی گروه خصوصی است. */
    val username: String = "",
    /** کد تصادفی لینک دعوت خصوصی (hamgap.online/+کد)؛ خالی یعنی لینکی ساخته نشده. */
    val inviteCode: String = ""
)

data class Message(
    val id: String = "",
    val senderId: String = "",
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
    val error: String? = null,
    /** داده فعلاً از حافظه‌ی گوشی آمده و هنوز سرور تأییدش نکرده (یعنی در حال به‌روزرسانی). */
    val fromCache: Boolean = false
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
    verified = getBoolean("verified") ?: false
)

fun DocumentSnapshot.toChatSummary(): ChatSummary = ChatSummary(
    chatId = getString("chatId") ?: id,
    peerUid = getString("peerUid").orEmpty(),
    peerName = getString("peerName").orEmpty(),
    lastText = getString("lastText").orEmpty(),
    lastSenderId = getString("lastSenderId").orEmpty(),
    unread = (getLong("unread") ?: 0L).toInt().coerceAtLeast(0),
    updatedAt = getTimestamp("updatedAt")?.toDate(),
    photoUrl = getString("photoUrl")?.takeIf { it.isNotBlank() },
    verified = getBoolean("verified") ?: false
)

fun DocumentSnapshot.toMessage(): Message = Message(
    id = id,
    senderId = getString("senderId").orEmpty(),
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
