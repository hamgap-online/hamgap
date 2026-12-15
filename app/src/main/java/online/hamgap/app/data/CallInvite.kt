package online.hamgap.app.data

import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

/**
 * یک زنگ تماس صوتی.
 *
 * سند در `users/{calleeUid}/incoming_call/current` می‌نشیند، یعنی کنار همان کاربری
 * که باید زنگ بخورد؛ پس هر طرف فقط یک سند را می‌خواند و هیچ کوئری یا ایندکس
 * ترکیبی لازم نیست. تماس تمام‌شده سندش پاک می‌شود، پس این مسیر همیشه یعنی
 * «الان یک تماس باز است».
 */
data class CallInvite(
    val callId: String = "",
    val room: String = "",
    val chatId: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val status: String = STATUS_RINGING,
    val video: Boolean = false,
    val createdAt: Date? = null,
    val answeredAt: Date? = null
) {
    val isRinging: Boolean get() = status == STATUS_RINGING
    val isActive: Boolean get() = status == STATUS_ACTIVE

    companion object {
        const val STATUS_RINGING = "ringing"
        const val STATUS_ACTIVE = "active"
        const val STATUS_DECLINED = "declined"

        /** سقف طول نام‌ها؛ قوانین Firestore هم همین را بازرسی می‌کنند. */
        const val MAX_NAME = 120
    }
}

fun DocumentSnapshot.toCallInvite(): CallInvite = CallInvite(
    callId = getString("callId").orEmpty(),
    room = getString("room").orEmpty(),
    chatId = getString("chatId").orEmpty(),
    callerId = getString("callerId").orEmpty(),
    callerName = getString("callerName").orEmpty(),
    calleeId = getString("calleeId").orEmpty(),
    calleeName = getString("calleeName").orEmpty(),
    status = getString("status") ?: CallInvite.STATUS_RINGING,
    video = getBoolean("video") ?: false,
    createdAt = getTimestamp("createdAt")?.toDate(),
    answeredAt = getTimestamp("answeredAt")?.toDate()
)
