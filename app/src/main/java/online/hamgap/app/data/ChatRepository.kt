package online.hamgap.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Data model
 *
 * users/{uid}                          profile + displayNameLower (search)
 * users/{uid}/chats/{chatId}           the chat list of that user (preview + unread counter)
 * chats/{chatId}                       { memberIds: [a, b], type: "direct", lastRead: {uid: ts} }
 * chats/{chatId}/messages/{messageId}  { senderId, type, text | imageUrl, createdAt }
 *
 * Every read is a query the security rules can prove, so no composite index and no "read the
 * whole collection" rule is needed. Writes never wait for the server: Firestore applies them to
 * the local cache at once, so sending works offline and the UI shows a clock until it syncs.
 */
class ChatRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private var cachedName: String? = null
    private var cachedFor: String? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val groupCache = java.util.concurrent.ConcurrentHashMap<String, GroupInfo>()

    private fun DocumentSnapshot.toGroupInfo(): GroupInfo? {
        if (!exists()) return null
        val members = (get("memberIds") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        return GroupInfo(
            name = getString("name").orEmpty().ifBlank { "گروه" },
            members = members,
            createdBy = getString("createdBy").orEmpty(),
            photoUrl = getString("photoUrl")?.takeIf { it.isNotBlank() },
            description = getString("description").orEmpty(),
            perms = GroupPerms.from(get("perms") as? Map<*, *>),
            verified = getBoolean("verified") ?: false,
            username = getString("username").orEmpty(),
            inviteCode = getString("inviteCode").orEmpty()
        )
    }

    /** نام و اعضای گروه؛ هر بار که عوض شوند تازه می‌رسد. */
    fun observeGroup(chatId: String): Flow<GroupInfo?> = callbackFlow {
        val registration = firestore.collection(CHATS).document(chatId)
            .addSnapshotListener { snapshot, _ ->
                val info = snapshot?.toGroupInfo()
                if (info != null) groupCache[chatId] = info
                trySend(info)
            }
        awaitClose { registration.remove() }
    }

    private suspend fun groupInfo(chatId: String): GroupInfo? {
        groupCache[chatId]?.let { return it }
        val info = firestore.collection(CHATS).document(chatId).get().await().toGroupInfo()
        if (info != null) groupCache[chatId] = info
        return info
    }

    /** گروه تازه می‌سازد و ردیفش را برای همه‌ی اعضا در فهرست گفت‌وگوها می‌گذارد. */
    suspend fun createGroup(name: String, others: List<String>): Result<String> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val clean = name.trim().take(60)
        require(clean.isNotEmpty()) { "نام گروه را بنویس" }
        val members = (listOf(uid) + others).distinct()
        require(members.size in 2..200) { "گروه باید از ۲ تا ۲۰۰ عضو داشته باشد" }
        val chatId = GROUP_PREFIX + firestore.collection(CHATS).document().id
        // اول سند گروه، بعد ردیف‌ها: قاعده‌ی ردیف‌ها عضویت را از همین سند می‌خواند.
        firestore.collection(CHATS).document(chatId).set(
            mapOf("memberIds" to members, "type" to "group", "name" to clean, "createdBy" to uid)
        ).await()
        val now = Timestamp.now()
        val batch = firestore.batch()
        members.forEach { member ->
            batch.set(summaryRef(member, chatId), summary(chatId, chatId, clean, "", "", now, 0))
        }
        batch.commit().await()
        groupCache[chatId] = GroupInfo(clean, members, uid)
        chatId
    }


    /**
     * نام، عکس، توضیحات و اختیارات گروه را عوض می‌کند (فقط سازنده؛ قاعده‌ی Firestore هم
     * همین را اجبار می‌کند). نام و عکس روی ردیف همه‌ی اعضا هم می‌نشیند تا فهرست‌شان
     * به‌روز شود.
     */
    suspend fun updateGroup(
        chatId: String,
        name: String,
        description: String,
        perms: GroupPerms,
        photoUrl: String?
    ): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = groupInfo(chatId) ?: error("گروه پیدا نشد")
        require(info.createdBy == uid) { "فقط سازنده‌ی گروه می‌تواند آن را ویرایش کند" }
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "نام گروه را بنویس" }
        val cleanDesc = description.trim().take(255)

        val chatRef = firestore.collection(CHATS).document(chatId)
        val patch = mutableMapOf<String, Any>(
            "name" to cleanName,
            "description" to cleanDesc,
            "perms" to perms.toMap()
        )
        if (photoUrl != null) patch["photoUrl"] = photoUrl
        chatRef.update(patch).await()

        val rowPatch = mutableMapOf<String, Any>("peerName" to cleanName)
        if (photoUrl != null) rowPatch["photoUrl"] = photoUrl
        val batch = firestore.batch()
        info.members.forEach { member ->
            batch.set(summaryRef(member, chatId), rowPatch, SetOptions.merge())
        }
        batch.commit().await()
        groupCache[chatId] = info.copy(
            name = cleanName,
            description = cleanDesc,
            perms = perms,
            photoUrl = photoUrl ?: info.photoUrl
        )
    }


    /** نام عمومی گروه‌ها: ۵ تا ۳۲ نویسه از a-z، ۰-۹ و _ . */
    fun isValidGroupHandle(handle: String): Boolean = GROUP_HANDLE_REGEX.matches(handle)

    /**
     * آیا این نام عمومی برای گروه [chatId] آزاد است؟ اگر خود همین گروه آن را دارد هم
     * «آزاد» حساب می‌شود تا ذخیره‌ی دوباره خطا ندهد.
     */
    suspend fun isGroupHandleFree(handle: String, chatId: String): Result<Boolean> = runCatching {
        val doc = firestore.collection(HANDLES).document(handle).get().await()
        !doc.exists() || doc.getString("chatId") == chatId
    }

    /**
     * نام عمومی گروه را می‌گذارد، عوض می‌کند یا (با رشته‌ی خالی) برمی‌دارد. گرفتن نام با
     * تراکنش انجام می‌شود تا دو نفر هم‌زمان یک نام را نگیرند؛ نام قبلی هم آزاد می‌شود.
     */
    suspend fun setGroupHandle(chatId: String, raw: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = groupInfo(chatId) ?: error("گروه پیدا نشد")
        require(info.createdBy == uid) { "فقط سازنده‌ی گروه می‌تواند لینک عمومی بگذارد" }
        val handle = raw.trim().removePrefix("@").lowercase()
        require(handle.isEmpty() || isValidGroupHandle(handle)) {
            "لینک باید ۵ تا ۳۲ نویسه از a-z، ۰-۹ و _ باشد"
        }
        val old = info.username
        if (handle == old) return@runCatching
        val chatRef = firestore.collection(CHATS).document(chatId)
        firestore.runTransaction { tx ->
            if (handle.isNotEmpty()) {
                val ref = firestore.collection(HANDLES).document(handle)
                val existing = tx.get(ref)
                if (existing.exists() && existing.getString("chatId") != chatId) {
                    throw IllegalStateException("این لینک قبلاً گرفته شده")
                }
                tx.set(ref, mapOf("chatId" to chatId, "ownerUid" to uid))
            }
            if (old.isNotEmpty()) tx.delete(firestore.collection(HANDLES).document(old))
            tx.update(chatRef, "username", handle)
            null
        }.await()
        groupCache[chatId] = info.copy(username = handle)
    }

    /** کد تصادفی ۲۲ نویسه‌ای برای لینک دعوت خصوصی. */
    private fun newInviteCode(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val random = java.security.SecureRandom()
        return buildString { repeat(22) { append(chars[random.nextInt(chars.length)]) } }
    }

    /**
     * لینک دعوت خصوصی گروه را می‌سازد؛ اگر [renew] درست باشد، لینک قبلی باطل و یکی تازه
     * ساخته می‌شود. کد برگردانده‌شده همان است که پشت `hamgap.online/+` می‌نشیند.
     */
    suspend fun createInviteLink(
        chatId: String,
        renew: Boolean = false,
        presetCode: String? = null
    ): Result<String> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = groupInfo(chatId) ?: error("گروه پیدا نشد")
        require(info.createdBy == uid) { "فقط سازنده‌ی گروه می‌تواند لینک دعوت بسازد" }
        if (info.inviteCode.isNotEmpty() && !renew) return@runCatching info.inviteCode
        val code = presetCode ?: newInviteCode()
        val chatRef = firestore.collection(CHATS).document(chatId)
        firestore.runTransaction { tx ->
            tx.set(firestore.collection(INVITES).document(code), mapOf("chatId" to chatId, "ownerUid" to uid))
            if (info.inviteCode.isNotEmpty()) tx.delete(firestore.collection(INVITES).document(info.inviteCode))
            tx.update(chatRef, "inviteCode", code)
            null
        }.await()
        groupCache[chatId] = info.copy(inviteCode = code)
        code
    }

    /**
     * گروه تازه را با تنظیمات لینکش می‌سازد: عمومی ([publicHandle] پر) یا خصوصی (لینک دعوت
     * تصادفی). گروه همیشه اول ساخته می‌شود؛ اگر گرفتن لینک نشد، گروه می‌ماند و
     * [CreatedGroup.linkError] دلیلش را می‌گوید.
     */
    suspend fun createGroupWithLink(
        name: String,
        others: List<String>,
        isPublic: Boolean,
        publicHandle: String,
        inviteCode: String? = null
    ): Result<CreatedGroup> = runCatching {
        val chatId = createGroup(name, others).getOrThrow()
        val linkResult = if (isPublic) setGroupHandle(chatId, publicHandle)
        else createInviteLink(chatId, presetCode = inviteCode).map { }
        CreatedGroup(chatId, linkResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            ?: linkResult.exceptionOrNull()?.let { "لینک ساخته نشد" })
    }

    data class CreatedGroup(val chatId: String, val linkError: String?)

    /** از گروه بیرون می‌روی: از اعضا کم می‌شوی و ردیفش از فهرست خودت پاک می‌شود. */
    suspend fun leaveGroup(chatId: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = groupInfo(chatId) ?: error("گروه پیدا نشد")
        require(info.createdBy != uid) { "سازنده نمی‌تواند بیرون برود؛ گروه را حذف کن" }
        firestore.collection(CHATS).document(chatId)
            .update("memberIds", FieldValue.arrayRemove(uid)).await()
        groupCache.remove(chatId)
        summaryRef(uid, chatId).delete().await()
    }

    /**
     * گروه را برای همه می‌بندد: ردیفش از فهرست همه‌ی اعضا پاک می‌شود. خود سند و
     * پیام‌ها می‌مانند (قوانین پاک‌کردن سند را نمی‌دهند)، ولی کسی دیگر راهی به آن ندارد.
     */
    /**
     * گروه را کامل پاک می‌کند: پیام‌ها، ردیف فهرست همه‌ی اعضا، لینک عمومی یا دعوت، و
     * خود سند گروه. اگر سند گروه نماند، گروه از فهرست پنل مدیریت هم می‌رود و اگر لینک
     * آزاد نشود، همان نام برای همیشه گرفته می‌ماند؛ پس هر دو در همین‌جا انجام می‌شوند.
     */
    suspend fun deleteGroup(chatId: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = groupInfo(chatId) ?: error("گروه پیدا نشد")
        require(info.createdBy == uid) { "فقط سازنده‌ی گروه می‌تواند آن را حذف کند" }
        val chatRef = firestore.collection(CHATS).document(chatId)

        // پیام‌ها دسته‌دسته، تا هیچ دسته‌ای از سقف ۵۰۰ عملیات رد نشود.
        chatRef.collection("messages").get().await().documents.chunked(400).forEach { part ->
            val batch = firestore.batch()
            part.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }

        info.members.chunked(400).forEach { part ->
            val batch = firestore.batch()
            part.forEach { member -> batch.delete(summaryRef(member, chatId)) }
            batch.commit().await()
        }

        // لینک آزاد می‌شود تا نام دوباره برای گروه دیگری در دسترس باشد.
        if (info.username.isNotEmpty()) {
            runCatching { firestore.collection(HANDLES).document(info.username).delete().await() }
        }
        if (info.inviteCode.isNotEmpty()) {
            runCatching { firestore.collection(INVITES).document(info.inviteCode).delete().await() }
        }

        chatRef.delete().await()
        groupCache.remove(chatId)
    }

    fun currentUid(): String? = auth.currentUser?.uid

    /** Forget everything tied to the previous account. */
    fun reset() {
        cachedName = null
        cachedFor = null
    }

    private val uidFlow: Flow<String?> = callbackFlow<String?> {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeChats(): Flow<ListState<ChatSummary>> = uidFlow.flatMapLatest { uid ->
        if (uid == null) {
            callbackFlow<ListState<ChatSummary>> {
                trySend(ListState(emptyList(), loading = false))
                awaitClose { }
            }
        } else {
            callbackFlow<ListState<ChatSummary>> {
                val registration = firestore.collection(AuthRepository.USERS).document(uid)
                    .collection(MY_CHATS)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                        if (error != null) {
                            trySend(ListState(emptyList(), loading = false, error = Errors.firestore(error)))
                        } else {
                            val items = snapshot?.documents?.map { it.toChatSummary() }.orEmpty()
                            trySend(
                                ListState(
                                    items,
                                    loading = false,
                                    fromCache = snapshot?.metadata?.isFromCache == true
                                )
                            )
                        }
                    }
                awaitClose { registration.remove() }
            }
        }
    }

    fun observeMessages(chatId: String): Flow<ListState<Message>> = callbackFlow {
        val registration = firestore.collection(CHATS).document(chatId)
            .collection(MESSAGES)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(300)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    trySend(ListState(emptyList(), loading = false, error = Errors.firestore(error)))
                } else {
                    val items = snapshot?.documents?.map { it.toMessage() }.orEmpty()
                    trySend(ListState(items, loading = false))
                }
            }
        awaitClose { registration.remove() }
    }

    /** uid -> time of the last message that person has seen. */
    fun observeReadMarks(chatId: String): Flow<Map<String, java.util.Date>> = callbackFlow<Map<String, java.util.Date>> {
        val registration = firestore.collection(CHATS).document(chatId)
            .addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.takeIf { it.exists() }?.readMarks().orEmpty())
            }
        awaitClose { registration.remove() }
    }.distinctUntilChanged()

    /** Opens the thread with [peer]. Idempotent, and it never reads a document the rules forbid. */
    suspend fun openDirectChat(peer: UserProfile): Result<String> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        require(uid != peer.uid) { "به خودت نمی‌توانی پیام بدهی" }
        val chatId = listOf(uid, peer.uid).sorted().joinToString("_")

        firestore.collection(CHATS).document(chatId).set(
            mapOf("memberIds" to listOf(uid, peer.uid), "type" to "direct"),
            SetOptions.merge()
        ).await()

        val peerName = peer.displayName.ifBlank { "کاربر" }
        val mine = summaryRef(uid, chatId)
        if (!mine.get().await().exists()) {
            mine.set(summary(chatId, peer.uid, peerName, "", "", Timestamp.now(), 0)).await()
        }
        // The other side only gets the link; the row shows up for them with the first message.
        summaryRef(peer.uid, chatId).set(
            mapOf("chatId" to chatId, "peerUid" to uid, "peerName" to myDisplayName()),
            SetOptions.merge()
        ).await()
        chatId
    }

    /**
     * نامی که کاربر برای این مخاطب انتخاب کرده را روی ردیف خودش می‌نشاند.
     *
     * هر عضو خلاصه‌ی گفت‌وگوی خودش را دارد، پس این نام فقط برای همین کاربر دیده می‌شود و
     * اسم پروفایل طرف مقابل را عوض نمی‌کند.
     */
    suspend fun renamePeer(chatId: String, name: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val clean = name.trim().take(60)
        if (clean.isNotEmpty()) {
            summaryRef(uid, chatId).set(mapOf("peerName" to clean), SetOptions.merge()).await()
        }
        Unit
    }

    suspend fun sendText(
        chatId: String,
        peerUid: String,
        peerName: String,
        text: String,
        onFailure: (Throwable) -> Unit
    ): Result<Unit> = runCatching {
        val body = text.trim()
        require(body.isNotEmpty()) { "پیام خالی است" }
        sendMessage(
            chatId, peerUid, peerName,
            message = mapOf("type" to Message.TYPE_TEXT, "text" to body),
            preview = body,
            onFailure = onFailure
        )
    }

    suspend fun sendImage(
        chatId: String,
        peerUid: String,
        peerName: String,
        jpeg: ByteArray,
        width: Int,
        height: Int,
        onProgress: (Float) -> Unit = {},
        onFailure: (Throwable) -> Unit
    ): Result<Unit> = runCatching {
        require(jpeg.isNotEmpty()) { "عکس خالی است" }
        val name = "hamgap-" + System.currentTimeMillis() + ".jpg"
        val uploaded = withContext(Dispatchers.IO) {
            DriveUploader.upload(jpeg, name, "image/jpeg", onProgress).getOrThrow()
        }
        sendMessage(
            chatId, peerUid, peerName,
            message = mapOf(
                "type" to Message.TYPE_IMAGE,
                "text" to "",
                "imageUrl" to (uploaded.imageUrl ?: uploaded.url),
                "imageWidth" to width,
                "imageHeight" to height
            ),
            preview = "📷 عکس",
            onFailure = onFailure
        )
    }

    /**
     * ردیف تماس در گفت‌وگو، مثل واتساپ.
     *
     * فقط زنگ‌زننده این پیام را می‌نویسد، پس هر تماس یک ردیف دارد و دو نسخه نمی‌شود؛
     * طرف مقابل همان ردیف را می‌بیند و بر اساس [status] و اینکه فرستنده کیست، متن
     * «بی‌پاسخ» یا «برای تماس دوباره بزن» را می‌گیرد.
     */
    suspend fun sendCallLog(
        chatId: String,
        peerUid: String,
        peerName: String,
        status: String,
        durationMs: Long,
        onFailure: (Throwable) -> Unit
    ): Result<Unit> = runCatching {
        require(chatId.isNotBlank() && peerUid.isNotBlank()) { "گفت‌وگو پیدا نشد" }
        val safeStatus = when (status) {
            Message.CALL_ANSWERED, Message.CALL_DECLINED -> status
            else -> Message.CALL_NO_ANSWER
        }
        sendMessage(
            chatId, peerUid, peerName,
            message = mapOf(
                "type" to Message.TYPE_CALL,
                "text" to "",
                "callStatus" to safeStatus,
                "durationMs" to durationMs.coerceIn(0L, MAX_CALL_MS)
            ),
            preview = CALL_PREVIEW,
            onFailure = onFailure
        )
    }

    /** Sends a recorded voice note as a playable card: link, length and a small waveform. */
    suspend fun sendVoice(
        chatId: String,
        peerUid: String,
        peerName: String,
        bytes: ByteArray,
        fileName: String,
        mime: String,
        durationMs: Long,
        waveform: List<Int>,
        onProgress: (Float) -> Unit = {},
        onFailure: (Throwable) -> Unit
    ): Result<Unit> = runCatching {
        require(bytes.isNotEmpty()) { "فایل خالی است" }
        val uploaded = withContext(Dispatchers.IO) {
            DriveUploader.upload(bytes, fileName, mime, onProgress).getOrThrow()
        }
        sendMessage(
            chatId, peerUid, peerName,
            message = mapOf(
                "type" to Message.TYPE_VOICE,
                "text" to "",
                "fileUrl" to uploaded.url,
                "fileName" to fileName,
                "fileSize" to bytes.size.toLong(),
                "mime" to mime,
                "durationMs" to durationMs,
                "waveform" to waveform
            ),
            preview = "🎤 پیام صوتی",
            onFailure = onFailure
        )
    }

    /** یک ویدیوی گالری؛ مثل فایل آپلود می‌شود ولی کارتش پخش‌کننده دارد. */
    suspend fun sendVideo(
        chatId: String,
        peerUid: String,
        peerName: String,
        bytes: ByteArray,
        fileName: String,
        mime: String,
        onProgress: (Float) -> Unit = {},
        onFailure: (Throwable) -> Unit
    ): Result<Unit> = runCatching {
        require(bytes.isNotEmpty()) { "فایل خالی است" }
        val name = fileName.ifBlank { "video-" + System.currentTimeMillis() + ".mp4" }
        val uploaded = withContext(Dispatchers.IO) {
            DriveUploader.upload(bytes, name, mime, onProgress).getOrThrow()
        }
        sendMessage(
            chatId, peerUid, peerName,
            message = mapOf(
                "type" to Message.TYPE_VIDEO,
                "text" to "",
                "fileUrl" to uploaded.url,
                "fileName" to name,
                "fileSize" to bytes.size.toLong(),
                "mime" to mime
            ),
            preview = "🎬 ویدیو",
            onFailure = onFailure
        )
    }

    /** Sends any other attachment: a PDF, a zip, a voice note — the bridge keeps the name. */
    suspend fun sendFile(
        chatId: String,
        peerUid: String,
        peerName: String,
        bytes: ByteArray,
        fileName: String,
        mime: String,
        onProgress: (Float) -> Unit = {},
        onFailure: (Throwable) -> Unit
    ): Result<Unit> = runCatching {
        require(bytes.isNotEmpty()) { "فایل خالی است" }
        val name = fileName.ifBlank { "file-" + System.currentTimeMillis() }
        val uploaded = withContext(Dispatchers.IO) {
            DriveUploader.upload(bytes, name, mime, onProgress).getOrThrow()
        }
        sendMessage(
            chatId, peerUid, peerName,
            message = mapOf(
                "type" to Message.TYPE_FILE,
                "text" to "",
                "fileUrl" to uploaded.url,
                "fileName" to name,
                "fileSize" to bytes.size.toLong(),
                "mime" to mime
            ),
            preview = "📎 " + name,
            onFailure = onFailure
        )
    }

    /** Marks everything in the chat as read for me and clears my unread counter. */
    fun markRead(chatId: String) {
        val uid = currentUid() ?: return
        firestore.collection(CHATS).document(chatId)
            .update(FieldPath.of("lastRead", uid), Timestamp.now())
            .addOnFailureListener { }
        summaryRef(uid, chatId).update("unread", 0)
            .addOnFailureListener { }
    }

    /** Removes the row from my own list. The other person keeps their copy. */
    suspend fun deleteChatForMe(chatId: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        summaryRef(uid, chatId).delete().await()
    }

    /** پیش‌نمایش ردیف خودم در فهرست گفت‌وگوها را خالی می‌کند. */
    fun clearPreview(chatId: String) {
        val uid = currentUid() ?: return
        summaryRef(uid, chatId).update(mapOf("lastText" to "", "unread" to 0))
            .addOnFailureListener { }
    }

    /** مثل [deleteChatForMe] ولی بدون انتظار برای سرور. */
    fun removeFromMyList(chatId: String) {
        val uid = currentUid() ?: return
        summaryRef(uid, chatId).delete().addOnFailureListener { }
    }

    /**
     * پیام خودم را برای هر دو طرف پاک می‌کند («حذف برای همه»).
     *
     * قواعد Firestore فقط به فرستنده اجازه‌ی حذف می‌دهند؛ پیام طرف مقابل تغییرناپذیر
     * است و برای آن فقط حذف محلی روی همین گوشی کار می‌کند. پیش‌نمایش فهرست
     * گفت‌وگوها هم بعد از حذف با آخرین پیام هماهنگ می‌شود تا متن پاک‌شده نمانَد.
     */
    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> = runCatching {
        currentUid() ?: error("وارد حساب نشده‌ای")
        val chatRef = firestore.collection(CHATS).document(chatId)
        chatRef.collection(MESSAGES).document(messageId).delete().await()
        // هماهنگ‌کردن پیش‌نمایش خطا را به کاربر نشان نمی‌دهد؛ خود حذف انجام شده است.
        runCatching { refreshPreview(chatRef) }
    }

    /** متن پیش‌نمایش فهرست گفت‌وگوها را با آخرین پیام باقی‌مانده یکی می‌کند. */
    private suspend fun refreshPreview(chatRef: DocumentReference) {
        val members = (chatRef.get().await().get("memberIds") as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        if (members.isEmpty()) return
        val newest = chatRef.collection(MESSAGES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .await()
            .documents
            .firstOrNull()
        val preview = when {
            newest == null -> ""
            newest.getString("text").orEmpty().isNotBlank() -> newest.getString("text").orEmpty()
            newest.getString("type") == Message.TYPE_IMAGE -> "عکس"
            newest.getString("type") == Message.TYPE_VIDEO -> "ویدئو"
            newest.getString("type") == Message.TYPE_VOICE -> "پیام صوتی"
            newest.getString("type") == Message.TYPE_CALL -> "تماس صوتی"
            else -> "فایل"
        }
        val sender = newest?.getString("senderId").orEmpty()
        val at = newest?.getTimestamp("createdAt")
        val batch = firestore.batch()
        batch.update(
            chatRef,
            mapOf(
                "lastText" to preview,
                "lastSenderId" to sender,
                "updatedAt" to (at ?: Timestamp.now())
            )
        )
        members.forEach { member ->
            batch.set(
                summaryRef(member, chatRef.id),
                mapOf("lastText" to preview, "lastSenderId" to sender),
                SetOptions.merge()
            )
        }
        batch.commit().await()
    }

    private fun sendMessage(
        chatId: String,
        peerUid: String,
        peerName: String,
        message: Map<String, Any>,
        preview: String,
        onFailure: (Throwable) -> Unit
    ) {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val now = Timestamp.now()
        if (isGroupId(chatId)) {
            sendGroupMessage(uid, chatId, now, message, preview, onFailure)
            return
        }
        val myName = myDisplayNameBlocking(uid)
        val chatRef = firestore.collection(CHATS).document(chatId)
        val messageRef = chatRef.collection(MESSAGES).document()

        val batch = firestore.batch()
        batch.set(messageRef, message + mapOf("senderId" to uid, "createdAt" to now))
        batch.update(
            chatRef,
            mapOf("lastText" to preview, "lastSenderId" to uid, "updatedAt" to now)
        )
        batch.set(
            summaryRef(uid, chatId),
            summary(chatId, peerUid, peerName, preview, uid, now, 0),
            SetOptions.merge()
        )
        batch.set(
            summaryRef(peerUid, chatId),
            summary(chatId, uid, myName, preview, uid, now, FieldValue.increment(1)),
            SetOptions.merge()
        )
        // Not awaited on purpose: the local cache already has the message.
        batch.commit().addOnFailureListener(onFailure)
    }

    /** پیام گروه: برای همه‌ی اعضا ردیف فهرست به‌روز می‌شود و شمارنده‌ی نخوانده یکی بالا می‌رود. */
    private fun sendGroupMessage(
        uid: String,
        chatId: String,
        now: Timestamp,
        message: Map<String, Any>,
        preview: String,
        onFailure: (Throwable) -> Unit
    ) {
        scope.launch {
            val info = runCatching { groupInfo(chatId) }.getOrNull()
            if (info == null) {
                onFailure(IllegalStateException("گروه پیدا نشد"))
                return@launch
            }
            val chatRef = firestore.collection(CHATS).document(chatId)
            val batch = firestore.batch()
            batch.set(
                chatRef.collection(MESSAGES).document(),
                message + mapOf("senderId" to uid, "createdAt" to now)
            )
            batch.update(
                chatRef,
                mapOf("lastText" to preview, "lastSenderId" to uid, "updatedAt" to now)
            )
            info.members.forEach { member ->
                val unread: Any = if (member == uid) 0 else FieldValue.increment(1)
                batch.set(
                    summaryRef(member, chatId),
                    summary(chatId, chatId, info.name, preview, uid, now, unread),
                    SetOptions.merge()
                )
            }
            batch.commit().addOnFailureListener(onFailure)
        }
    }

    private fun summary(
        chatId: String,
        peerUid: String,
        peerName: String,
        lastText: String,
        senderId: String,
        at: Timestamp,
        unread: Any
    ): Map<String, Any> = mapOf(
        "chatId" to chatId,
        "peerUid" to peerUid,
        "peerName" to peerName,
        "lastText" to lastText,
        "lastSenderId" to senderId,
        "unread" to unread,
        "updatedAt" to at
    )

    private fun summaryRef(ownerUid: String, chatId: String) =
        firestore.collection(AuthRepository.USERS).document(ownerUid)
            .collection(MY_CHATS).document(chatId)

    private suspend fun myDisplayName(): String {
        val uid = currentUid() ?: return ""
        if (cachedFor == uid) cachedName?.let { return it }
        val snapshot = runCatching {
            firestore.collection(AuthRepository.USERS).document(uid).get().await()
        }.getOrNull()
        return rememberName(uid, snapshot?.getString("displayName"))
    }

    /** Cache only, never the network, so sending offline does not stall. */
    private fun myDisplayNameBlocking(uid: String): String {
        if (cachedFor == uid) cachedName?.let { return it }
        return rememberName(uid, null)
    }

    private fun rememberName(uid: String, fromServer: String?): String {
        val name = fromServer?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "کاربر"
        if (fromServer != null) {
            cachedName = name
            cachedFor = uid
        }
        return name
    }

    /** Called when the profile name is known or edited. */
    fun updateCachedName(uid: String, name: String) {
        if (name.isNotBlank()) {
            cachedName = name
            cachedFor = uid
        }
    }

    companion object {
        const val CHATS = "chats"
        const val MESSAGES = "messages"
        const val MY_CHATS = "chats"
        const val HANDLES = "handles"
        const val INVITES = "invites"
        val GROUP_HANDLE_REGEX = Regex("^[a-z0-9_]{5,32}$")

        /** پیش‌نمایش ردیف تماس در فهرست گفت‌وگوها. */
        const val CALL_PREVIEW = "📞 تماس صوتی"

        /** سقف مدت تماس که در پیام ذخیره می‌شود (۲۴ ساعت)؛ قوانین هم همین را می‌پذیرند. */
        const val MAX_CALL_MS = 86_400_000L
    }
}
