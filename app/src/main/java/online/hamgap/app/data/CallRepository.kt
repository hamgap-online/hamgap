package online.hamgap.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * زنگ تماس صوتی و وضعیتش.
 *
 * هر تماس یک سند کوتاه‌عمر است در `users/{calleeUid}/incoming_call/current`:
 * زنگ‌زننده می‌نویسدش، زنگ‌خورده «پذیرفتن» یا «رد کردن» را روی همان سند می‌گذارد و
 * هر دو طرف با یک شنونده‌ی ساده خبردار می‌شوند. با قطع تماس سند پاک می‌شود.
 *
 * صدای تماس از این سند نمی‌آید: سند فقط «کی به کی زنگ زد و کدام اتاق» را می‌گوید و
 * خود صدا داخل اتاق جابه‌جا می‌شود.
 */
class CallRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {

    fun currentUid(): String? = auth.currentUser?.uid

    private fun inviteRef(calleeUid: String) = firestore
        .collection(AuthRepository.USERS)
        .document(calleeUid)
        .collection(INCOMING)
        .document(CURRENT)

    /** وضعیت تماس بازِ این کاربر؛ null یعنی هیچ تماسی باز نیست. */
    fun observeInvite(calleeUid: String): Flow<CallInvite?> = callbackFlow {
        val registration = inviteRef(calleeUid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snapshot?.takeIf { it.exists() }?.toCallInvite())
        }
        awaitClose { registration.remove() }
    }

    /**
     * یک زنگ تازه برای [calleeUid] می‌گذارد. اگر همان لحظه تماس بازی روی سند باشد،
     * همان بازنویسی می‌شود تا دو تماس هم‌زمان روی یک سند نمانند.
     */
    suspend fun invite(
        chatId: String,
        calleeUid: String,
        calleeName: String,
        callerName: String
    ): Result<CallInvite> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        require(uid != calleeUid) { "به خودت نمی‌توانی زنگ بزنی" }
        require(chatId.isNotBlank()) { "گفت‌وگو پیدا نشد" }

        // اگر نام زنگ‌زننده از رابط کاربری نیامده باشد، از پروفایل خودش خوانده می‌شود.
        val myName = callerName.trim().take(CallInvite.MAX_NAME).ifBlank {
            runCatching {
                firestore.collection(AuthRepository.USERS).document(uid).get().await()
                    .getString("displayName").orEmpty()
            }.getOrDefault("").trim().take(CallInvite.MAX_NAME)
        }.ifBlank { "کاربر" }

        val callId = UUID.randomUUID().toString().replace("-", "").take(20)
        val invite = CallInvite(
            callId = callId,
            room = ROOM_PREFIX + callId,
            chatId = chatId,
            callerId = uid,
            callerName = myName,
            calleeId = calleeUid,
            calleeName = calleeName.trim().take(CallInvite.MAX_NAME).ifBlank { "کاربر" },
            status = CallInvite.STATUS_RINGING,
            video = false
        )
        inviteRef(calleeUid).set(
            mapOf(
                "callId" to invite.callId,
                "room" to invite.room,
                "chatId" to invite.chatId,
                "callerId" to invite.callerId,
                "callerName" to invite.callerName,
                "calleeId" to invite.calleeId,
                "calleeName" to invite.calleeName,
                "status" to invite.status,
                "video" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "answeredAt" to null
            )
        ).await()
        invite
    }

    /** زنگ‌خورده تماس را برمی‌دارد. */
    suspend fun accept(calleeUid: String): Result<Unit> = runCatching {
        inviteRef(calleeUid).set(
            mapOf(
                "status" to CallInvite.STATUS_ACTIVE,
                "answeredAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    /** زنگ‌خورده رد می‌کند؛ زنگ‌زننده از همین خبردار می‌شود. */
    suspend fun decline(calleeUid: String): Result<Unit> = runCatching {
        inviteRef(calleeUid).set(
            mapOf("status" to CallInvite.STATUS_DECLINED),
            SetOptions.merge()
        ).await()
    }

    /** پایان تماس یا لغو زنگ: سند پاک می‌شود تا هیچ تماس بازی نماند. */
    suspend fun clear(calleeUid: String): Result<Unit> = runCatching {
        inviteRef(calleeUid).delete().await()
    }

    companion object {
        const val INCOMING = "incoming_call"
        const val CURRENT = "current"

        /** پیشوند اتاق؛ نام اتاق باید فقط حرف و رقم باشد. */
        const val ROOM_PREFIX = "hamgap"
    }
}
