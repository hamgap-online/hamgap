package online.hamgap.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    /** Optional family name. displayName already contains "first last", this only lets the edit page split it again. */
    val lastName: String = "",
    /** Public handle shown as @username; created once from the address and then kept. */
    val username: String = "",
    val bio: String = "",
    val photoUrl: String? = null,
    val lastSeen: Date? = null,
    val hideLastSeen: Boolean = false,
    /** تیک آبی؛ فقط از اپ مدیریت تنظیم می‌شود. */
    val verified: Boolean = false,
    /** True until the confirmation link mailed at sign up is clicked. */
    val pendingVerification: Boolean = false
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
    val updatedAt: Date? = null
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
    val createdAt: Date? = null,
    val pending: Boolean = false
) {
    val isImage: Boolean
        get() = type == TYPE_IMAGE && !imageUrl.isNullOrBlank()

    val isFile: Boolean
        get() = type == TYPE_FILE && !fileUrl.isNullOrBlank()

    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_IMAGE = "image"
        const val TYPE_FILE = "file"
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
    pendingVerification = getBoolean("pendingVerification") ?: false
)

fun DocumentSnapshot.toChatSummary(): ChatSummary = ChatSummary(
    chatId = getString("chatId") ?: id,
    peerUid = getString("peerUid").orEmpty(),
    peerName = getString("peerName").orEmpty(),
    lastText = getString("lastText").orEmpty(),
    lastSenderId = getString("lastSenderId").orEmpty(),
    unread = (getLong("unread") ?: 0L).toInt().coerceAtLeast(0),
    updatedAt = getTimestamp("updatedAt")?.toDate()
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
