package online.hamgap.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Data model
 *
 * users/{uid}                          profile + displayNameLower (search)
 * users/{uid}/chats/{chatId}           the chat list of that user, with a denormalised preview
 * chats/{chatId}                       { memberIds: [a, b], type: "direct" }
 * chats/{chatId}/messages/{messageId}  { senderId, text, createdAt }
 *
 * The chat list is read from the user's own subcollection, so every query is one the security
 * rules can prove: no composite index and no "read the whole collection" rule is required.
 */
class ChatRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private var cachedName: String? = null

    fun currentUid(): String? = auth.currentUser?.uid

    fun observeChats(): Flow<ListState<ChatSummary>> = callbackFlow {
        val uid = currentUid()
        if (uid == null) {
            trySend(ListState(emptyList(), loading = false))
            awaitClose { }
            return@callbackFlow
        }
        val registration = firestore.collection(AuthRepository.USERS).document(uid)
            .collection(MY_CHATS)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(ListState(emptyList(), loading = false, error = Errors.firestore(error)))
                } else {
                    val items = snapshot?.documents?.map { it.toChatSummary() }.orEmpty()
                    trySend(ListState(items, loading = false))
                }
            }
        awaitClose { registration.remove() }
    }

    fun observeMessages(chatId: String): Flow<ListState<Message>> = callbackFlow {
        val registration = firestore.collection(CHATS).document(chatId)
            .collection(MESSAGES)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(300)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(ListState(emptyList(), loading = false, error = Errors.firestore(error)))
                } else {
                    val items = snapshot?.documents?.map { it.toMessage() }.orEmpty()
                    trySend(ListState(items, loading = false))
                }
            }
        awaitClose { registration.remove() }
    }

    /** Opens the thread with [peer], creating the chat document and both list entries once. */
    suspend fun openDirectChat(peer: UserProfile): Result<String> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        require(uid != peer.uid) { "به خودت نمی‌توانی پیام بدهی" }
        val chatId = listOf(uid, peer.uid).sorted().joinToString("_")
        val chatRef = firestore.collection(CHATS).document(chatId)

        if (!chatRef.get().await().exists()) {
            chatRef.set(
                mapOf(
                    "memberIds" to listOf(uid, peer.uid),
                    "type" to "direct",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastText" to "",
                    "lastSenderId" to ""
                )
            ).await()
        }

        val peerName = peer.displayName.ifBlank { peer.email }
        val myName = myDisplayName()
        ensureSummary(uid, chatId, peer.uid, peerName)
        ensureSummary(peer.uid, chatId, uid, myName)
        chatId
    }

    suspend fun sendText(chatId: String, peerUid: String, peerName: String, text: String): Result<Unit> =
        runCatching {
            val body = text.trim()
            require(body.isNotEmpty()) { "پیام خالی است" }
            sendMessage(
                chatId = chatId,
                peerUid = peerUid,
                peerName = peerName,
                message = mapOf("type" to Message.TYPE_TEXT, "text" to body),
                preview = body
            )
        }

    suspend fun sendImage(
        chatId: String,
        peerUid: String,
        peerName: String,
        jpeg: ByteArray
    ): Result<Unit> = runCatching {
        require(jpeg.isNotEmpty()) { "عکس خالی است" }
        val url = withContext(Dispatchers.IO) { DriveUploader.upload(jpeg).getOrThrow() }
        sendMessage(
            chatId = chatId,
            peerUid = peerUid,
            peerName = peerName,
            message = mapOf(
                "type" to Message.TYPE_IMAGE,
                "text" to "",
                "imageUrl" to url
            ),
            preview = "📷 عکس"
        )
    }

    private suspend fun sendMessage(
        chatId: String,
        peerUid: String,
        peerName: String,
        message: Map<String, Any>,
        preview: String
    ) {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val now = Timestamp.now()
        val myName = myDisplayName()
        val messageRef = firestore.collection(CHATS).document(chatId)
            .collection(MESSAGES).document()

        val batch = firestore.batch()
        batch.set(messageRef, message + mapOf("senderId" to uid, "createdAt" to now))
        batch.update(
            firestore.collection(CHATS).document(chatId),
            mapOf("lastText" to preview, "lastSenderId" to uid, "updatedAt" to now)
        )
        batch.set(
            summaryRef(uid, chatId),
            summary(chatId, peerUid, peerName, preview, uid, now),
            SetOptions.merge()
        )
        batch.set(
            summaryRef(peerUid, chatId),
            summary(chatId, uid, myName, preview, uid, now),
            SetOptions.merge()
        )
        batch.commit().await()
    }

    private fun summary(
        chatId: String,
        peerUid: String,
        peerName: String,
        lastText: String,
        senderId: String,
        at: Timestamp
    ): Map<String, Any> = mapOf(
        "chatId" to chatId,
        "peerUid" to peerUid,
        "peerName" to peerName,
        "lastText" to lastText,
        "lastSenderId" to senderId,
        "updatedAt" to at
    )

    private fun summaryRef(ownerUid: String, chatId: String) =
        firestore.collection(AuthRepository.USERS).document(ownerUid)
            .collection(MY_CHATS).document(chatId)

    private suspend fun ensureSummary(
        ownerUid: String,
        chatId: String,
        peerUid: String,
        peerName: String
    ) {
        val ref = summaryRef(ownerUid, chatId)
        if (ref.get().await().exists()) return
        ref.set(
            summary(chatId, peerUid, peerName, "", "", Timestamp.now())
        ).await()
    }

    private suspend fun myDisplayName(): String {
        cachedName?.let { return it }
        val uid = currentUid() ?: return ""
        val snapshot = runCatching {
            firestore.collection(AuthRepository.USERS).document(uid).get().await()
        }.getOrNull()
        val name = snapshot?.getString("displayName")?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "کاربر"
        cachedName = name
        return name
    }

    companion object {
        const val CHATS = "chats"
        const val MESSAGES = "messages"
        const val MY_CHATS = "chats"
    }
}
