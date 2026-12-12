package online.hamgap.app.data

import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val email: String = ""
)

/** One row of the chat list. Lives in users/{uid}/chats/{chatId}. */
data class ChatSummary(
    val chatId: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val lastText: String = "",
    val lastSenderId: String = "",
    val updatedAt: Date? = null
)

data class Message(
    val id: String = "",
    val senderId: String = "",
    val text: String = "",
    val type: String = TYPE_TEXT,
    val imageUrl: String? = null,
    val imageData: String? = null,
    val createdAt: Date? = null
) {
    val isImage: Boolean
        get() = type == TYPE_IMAGE && (!imageUrl.isNullOrBlank() || !imageData.isNullOrBlank())

    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_IMAGE = "image"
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
    email = getString("email").orEmpty()
)

fun DocumentSnapshot.toChatSummary(): ChatSummary = ChatSummary(
    chatId = getString("chatId") ?: id,
    peerUid = getString("peerUid").orEmpty(),
    peerName = getString("peerName").orEmpty(),
    lastText = getString("lastText").orEmpty(),
    lastSenderId = getString("lastSenderId").orEmpty(),
    updatedAt = getTimestamp("updatedAt")?.toDate()
)

fun DocumentSnapshot.toMessage(): Message = Message(
    id = id,
    senderId = getString("senderId").orEmpty(),
    text = getString("text").orEmpty(),
    type = getString("type") ?: Message.TYPE_TEXT,
    imageUrl = getString("imageUrl"),
    imageData = getString("imageData"),
    createdAt = getTimestamp("createdAt")?.toDate()
)
