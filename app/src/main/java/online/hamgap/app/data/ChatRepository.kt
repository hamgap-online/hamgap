package online.hamgap.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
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
 * chats/{chatId}                       { memberIds: [a, b], type: "direct" | "group" | "channel",
 *                                        title, description, ownerId, adminIds, lastRead: {uid: ts} }
 * chats/{chatId}/messages/{messageId}  { senderId, senderName, type, text | imageUrl, createdAt }
 *
 * گروه و کانال هم روی همین سند chats سوارند: فقط memberIds چند نفره می‌شود و نام و
 * مدیرها کنارش می‌نشینند. پس فهرست گفت‌وگوها، پیام‌ها و تیک خوانده‌شدن برای هر سه
 * نوع یکی است و کد جداگانه‌ای لازم ندارد.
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

    /**
     * آخرین نسخه‌ی سند هر گفت‌وگو که شنونده‌ها دیده‌اند.
     *
     * ارسال پیام برای همه‌ی اعضای گروه باید ردیف بسازد؛ این کش همان فهرست اعضا را
     * بدون یک خواندن اضافه در اختیار می‌گذارد. اگر خالی بود، [chatInfoOf] یک‌بار
     * سند را می‌خواند.
     */
    private val chatCache = java.util.concurrent.ConcurrentHashMap<String, ChatInfo>()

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
                val doc = snapshot?.takeIf { it.exists() }
                if (doc != null) runCatching { chatCache[chatId] = doc.toChatInfo() }
                trySend(doc?.readMarks().orEmpty())
            }
        awaitClose { registration.remove() }
    }.distinctUntilChanged()

    /**
     * سند گفت‌وگو: نوع (دونفره/گروه/کانال)، نام، اعضا و مدیرها.
     *
     * برای گفت‌وگوی دونفره هم کار می‌کند و فقط `isDirect` می‌دهد، پس صفحه‌ی چت یک
     * شنونده دارد و بر اساس نوعش هدر و اجازه‌ی نوشتن را می‌سازد.
     */
    fun observeChatInfo(chatId: String): Flow<ChatInfo?> = callbackFlow {
        val registration = firestore.collection(CHATS).document(chatId)
            .addSnapshotListener { snapshot, _ ->
                val info = snapshot?.takeIf { it.exists() }?.toChatInfo()
                if (info != null) chatCache[chatId] = info
                trySend(info)
            }
        awaitClose { registration.remove() }
    }.distinctUntilChanged()

    /**
     * گروه یا کانال تازه می‌سازد و شناسه‌ی گفت‌وگو را برمی‌گرداند.
     *
     * اول خود سند گفت‌وگو نوشته می‌شود و بعد ردیف فهرست همه‌ی اعضا؛ قواعد Firestore
     * در یک بچ، سندِ ساخته‌نشده را نمی‌بینند، پس این دو نمی‌توانند هم‌زمان بروند.
     * [ChatKind.CHANNEL] بدون عضو هم ساخته می‌شود (کانال بی‌مشترک) ولی گروه دست‌کم
     * یک نفر دیگر می‌خواهد.
     */
    suspend fun createChat(
        type: String,
        title: String,
        description: String,
        members: List<UserProfile>,
        link: String = ""
    ): Result<String> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        require(type == ChatKind.GROUP || type == ChatKind.CHANNEL) { "نوع گفت‌وگو نامعتبر است" }
        val clean = title.trim().take(MAX_TITLE).trim()
        require(clean.isNotEmpty()) { "یک نام برای این گفت‌وگو بنویس" }
        val ids = (listOf(uid) + members.map { it.uid }).distinct()
        require(type == ChatKind.CHANNEL || ids.size >= 2) { "دست‌کم یک نفر را انتخاب کن" }
        val publicLink = ChatLinks.normalize(link)
        require(publicLink.isEmpty() || ChatLinks.isValid(publicLink)) {
            "لینک باید ۵ تا ۳۲ نویسه باشد: حروف کوچک انگلیسی، رقم و زیرخط"
        }
        // هر لینک فقط برای یک گروه یا کانال است؛ قبل از ساختن بررسی می‌شود تا
        // گفت‌وگوی بی‌لینک ساخته نشود. قواعد Firestore هم همین را تضمین می‌کنند.
        if (publicLink.isNotEmpty()) {
            val links = firestore.collection(LINKS)
            val taken = links.document(publicLink).get().await()
            if (taken.exists()) {
                // اگر گروه یا کانال قدیمی حذف شده باشد لینکش یتیم مانده است؛ همان‌جا
                // آزادش می‌کنیم تا نام دوباره برای کانال تازه قابل استفاده باشد.
                runCatching { links.document(publicLink).delete().await() }
                val still = links.document(publicLink).get().await()
                require(!still.exists()) {
                    "این لینک قبلاً برای یک گروه یا کانال دیگر گرفته شده است"
                }
            }
        }

        val now = Timestamp.now()
        val chatRef = firestore.collection(CHATS).document()
        val about = description.trim().take(MAX_DESCRIPTION)
        val info = ChatInfo(
            chatId = chatRef.id,
            type = type,
            title = clean,
            description = about,
            link = publicLink,
            ownerId = uid,
            adminIds = listOf(uid),
            memberIds = ids
        )

        chatRef.set(
            mapOf(
                "memberIds" to ids,
                "type" to type,
                "title" to clean,
                "description" to about,
                "link" to publicLink,
                "ownerId" to uid,
                "adminIds" to listOf(uid),
                "createdAt" to now,
                "lastText" to "",
                "lastSenderId" to "",
                "lastSenderName" to "",
                "updatedAt" to now
            )
        ).await()
        chatCache[chatRef.id] = info

        // لینک عمومی سند جدا دارد تا کاربری که عضو نیست هم بتواند بازش کند.
        if (publicLink.isNotEmpty()) {
            firestore.collection(LINKS).document(publicLink).set(
                mapOf(
                    "chatId" to chatRef.id,
                    "type" to type,
                    "title" to clean,
                    "ownerId" to uid,
                    "memberCount" to ids.size
                )
            ).await()
        }

        val batch = firestore.batch()
        ids.forEach { member ->
            batch.set(
                summaryRef(member, chatRef.id),
                mapOf(
                    "chatId" to chatRef.id,
                    "peerUid" to "",
                    "peerName" to clean,
                    "chatType" to type,
                    "title" to clean,
                    "memberCount" to ids.size,
                    "lastText" to "",
                    "lastSenderId" to "",
                    "lastSenderName" to "",
                    "unread" to 0,
                    "updatedAt" to now
                )
            )
        }
        batch.commit().await()
        chatRef.id
    }

    // ------------------------------------------------------------------
    // مدیریت گروه و کانال
    // ------------------------------------------------------------------

    /**
     * نام و توضیح را عوض می‌کند و نام را روی ردیف فهرست همه‌ی اعضا هم می‌نویسد، تا
     * بدون باز کردن گفت‌وگو هم نام تازه دیده شود. فقط سازنده و مدیرها.
     */
    suspend fun updateChatDetails(
        chatId: String,
        title: String,
        description: String
    ): Result<Unit> = runCatching {
        val info = requireManager(chatId)
        val clean = title.trim().take(MAX_TITLE).trim()
        require(clean.isNotEmpty()) { "نام نمی‌تواند خالی باشد" }
        val about = description.trim().take(MAX_DESCRIPTION)
        firestore.collection(CHATS).document(chatId)
            .set(mapOf("title" to clean, "description" to about), SetOptions.merge()).await()
        val batch = firestore.batch()
        info.memberIds.forEach { member ->
            batch.set(
                summaryRef(member, chatId),
                mapOf("title" to clean, "peerName" to clean),
                SetOptions.merge()
            )
        }
        batch.commit().await()
        chatCache[chatId] = info.copy(title = clean, description = about)
    }

    /**
     * عکس گروه یا کانال را عوض می‌کند و همان آدرس را روی ردیف فهرست همه‌ی اعضا
     * می‌نویسد تا در فهرست گفت‌وگوها هم دیده شود. با null پاک می‌شود.
     */
    suspend fun updateChatPhoto(chatId: String, url: String?): Result<Unit> = runCatching {
        val info = requireManager(chatId)
        val clean = url?.takeIf { it.isNotBlank() }
        val patch: Map<String, Any> =
            if (clean == null) mapOf("photoUrl" to FieldValue.delete())
            else mapOf("photoUrl" to clean)
        firestore.collection(CHATS).document(chatId).set(patch, SetOptions.merge()).await()
        val batch = firestore.batch()
        info.memberIds.forEach { member ->
            batch.set(summaryRef(member, chatId), patch, SetOptions.merge())
        }
        batch.commit().await()
        // همان عکس روی سند لینک هم می‌نشیند تا جست‌وجو و صفحه‌ی عضویت نشانش بدهند.
        if (info.link.isNotBlank()) {
            runCatching {
                firestore.collection(LINKS).document(info.link).set(patch, SetOptions.merge()).await()
            }
        }
        chatCache[chatId] = info.copy(photoUrl = clean)
    }

    /**
     * سند لینک را با مقدار زنده‌ی سند chats یکی می‌کند (عکس و تیک آبی).
     * فقط سازنده اجازه‌ی نوشتن دارد؛ برای چت‌های قدیمی که پیش از این فیلدها ساخته
     * شده‌اند و برای تیکی که مدیر داده، یک بار و بی‌صدا اجرا می‌شود.
     */
    suspend fun syncLinkDoc(info: ChatInfo) {
        if (info.link.isBlank() || info.ownerId != currentUid()) return
        runCatching {
            val ref = firestore.collection(LINKS).document(info.link)
            val row = ref.get().await()
            if (!row.exists() || row.getString("chatId") != info.chatId) return
            val photo = info.photoUrl?.takeIf { it.isNotBlank() }
            val patch = mutableMapOf<String, Any>()
            if (row.getString("photoUrl")?.takeIf { it.isNotBlank() } != photo) {
                patch["photoUrl"] = photo ?: FieldValue.delete()
            }
            if ((row.getBoolean("verified") == true) != info.verified) {
                patch["verified"] = info.verified
            }
            if (patch.isEmpty()) return
            // سند کامل را دوباره می‌نویسیم چون قواعد برای سازنده کل سند را بررسی می‌کنند.
            val full = mutableMapOf<String, Any>(
                "chatId" to info.chatId,
                "type" to info.type,
                "title" to info.title,
                "ownerId" to info.ownerId,
                "memberCount" to info.memberIds.size
            )
            full.putAll(patch)
            ref.set(full, SetOptions.merge()).await()
        }
    }

    /** لینک عمومی آزاد است؟ لینکی که سند ندارد آزاد است. */
    suspend fun isLinkFree(rawLink: String): Boolean = runCatching {
        val link = ChatLinks.normalize(rawLink)
        if (!ChatLinks.isValid(link)) return@runCatching false
        !firestore.collection(LINKS).document(link).get().await().exists()
    }.getOrDefault(false)

    /**
     * لینک عمومی گروه یا کانال را تنظیم می‌کند و لینک قبلی را آزاد می‌کند تا
     * دیگری بتواند بگیردش. فقط سازنده و مدیرها.
     */
    suspend fun updateChatLink(chatId: String, rawLink: String): Result<Unit> = runCatching {
        val info = requireManager(chatId)
        require(info.isMany) { "فقط گروه و کانال لینک عمومی دارند" }
        val link = ChatLinks.normalize(rawLink)
        require(ChatLinks.isValid(link)) {
            "لینک باید ۵ تا ۳۲ نویسه باشد: حروف کوچک انگلیسی، رقم و زیرخط"
        }
        val links = firestore.collection(LINKS)
        if (link != info.link) {
            val taken = links.document(link).get().await()
            if (taken.exists() && taken.getString("chatId") != chatId) {
                // لینک یتیم (گفت‌وگوی حذف‌شده) آزاد می‌شود؛ لینک زنده خطا می‌دهد.
                runCatching { links.document(link).delete().await() }
                val still = links.document(link).get().await()
                require(!still.exists()) { "این لینک قبلاً گرفته شده است" }
            }
            if (info.link.isNotBlank()) {
                val old = links.document(info.link).get().await()
                if (old.exists() && old.getString("chatId") == chatId) {
                    links.document(info.link).delete().await()
                }
            }
            links.document(link).set(
                mapOf(
                    "chatId" to chatId,
                    "type" to info.type,
                    "title" to info.title,
                    "ownerId" to info.ownerId,
                    "memberCount" to info.memberIds.size
                ) + (info.photoUrl?.takeIf { it.isNotBlank() }?.let { mapOf("photoUrl" to it) } ?: emptyMap())
                  + (if (info.verified) mapOf("verified" to true) else emptyMap())
            ).await()
            firestore.collection(CHATS).document(chatId)
                .set(mapOf("link" to link), SetOptions.merge()).await()
        }
        chatCache[chatId] = info.copy(link = link)
    }

    /**
     * مقصد یک لینک عمومی. برای کاربری که عضو نیست هم کار می‌کند، چون از سند
     * عمومی [LINKS] خوانده می‌شود نه از سند گفت‌وگو.
     */
    suspend fun resolveLink(rawLink: String): LinkTarget? = runCatching {
        val link = ChatLinks.normalize(rawLink)
        if (!ChatLinks.isValid(link)) return@runCatching null
        val row = firestore.collection(LINKS).document(link).get().await()
        if (!row.exists()) return@runCatching null
        val chatId = row.getString("chatId")?.takeIf { it.isNotBlank() } ?: return@runCatching null
        val info = chatInfoOf(chatId)
        LinkTarget(
            chatId = chatId,
            type = row.getString("type") ?: info?.type.orEmpty(),
            title = row.getString("title")?.takeIf { it.isNotBlank() } ?: info?.title.orEmpty(),
            link = link,
            memberCount = (row.getLong("memberCount") ?: 0L).toInt(),
            joined = info?.memberIds?.contains(currentUid()) == true,
            photoUrl = row.getString("photoUrl")?.takeIf { it.isNotBlank() } ?: info?.photoUrl,
            verified = row.getBoolean("verified") == true || info?.verified == true
        )
    }.getOrNull()

    /**
     * جست‌وجوی گروه و کانال با نام کاربری‌شان (همان لینک عمومی).
     *
     * از مجموعه‌ی [LINKS] خوانده می‌شود نه از سند گفت‌وگو، چون سند chats برای
     * کسی که عضو نیست بسته است و کاربر باید بتواند کانال را پیدا کند.
     */
    suspend fun searchLinks(term: String): Result<List<LinkTarget>> = runCatching {
        val query = ChatLinks.normalize(term)
        if (query.length < 2) return@runCatching emptyList()
        val snapshot = firestore.collection(LINKS)
            .orderBy(com.google.firebase.firestore.FieldPath.documentId())
            .startAt(query).endAt(query + "\uF8FF")
            .limit(12)
            .get().await()
        val me = currentUid()
        snapshot.documents.mapNotNull { row ->
            val chatId = row.getString("chatId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val members = runCatching { chatInfoOf(chatId)?.memberIds }.getOrNull()
            LinkTarget(
                chatId = chatId,
                type = row.getString("type").orEmpty(),
                title = row.getString("title").orEmpty(),
                link = row.id,
                memberCount = (row.getLong("memberCount") ?: 0L).toInt(),
                joined = me != null && members?.contains(me) == true,
                photoUrl = row.getString("photoUrl")?.takeIf { it.isNotBlank() },
                verified = row.getBoolean("verified") == true
            )
        }
    }

    /**
     * عضویت با لینک عمومی. کاربر فقط خودش را اضافه می‌کند و ردیف فهرست خودش را
     * می‌سازد؛ قواعد Firestore هم همین یک کار را اجازه می‌دهند.
     */
    suspend fun joinByLink(rawLink: String): Result<String> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val link = ChatLinks.normalize(rawLink)
        require(ChatLinks.isValid(link)) { "این لینک معتبر نیست" }
        val row = firestore.collection(LINKS).document(link).get().await()
        require(row.exists()) { "این لینک پیدا نشد" }
        val chatId = row.getString("chatId")?.takeIf { it.isNotBlank() }
            ?: error("این لینک پیدا نشد")
        val title = row.getString("title").orEmpty()
        val type = row.getString("type").orEmpty().ifBlank { ChatKind.GROUP }
        val before = (row.getLong("memberCount") ?: 0L).toInt()

        firestore.collection(CHATS).document(chatId)
            .update("memberIds", FieldValue.arrayUnion(uid)).await()

        // بعد از عضویت، سند گفت‌وگو خواندنی است؛ نام و شمار اعضا از خودش گرفته می‌شود
        // تا عدد لینک و ردیف فهرست با واقعیت یکی بماند.
        val fresh = runCatching {
            firestore.collection(CHATS).document(chatId).get().await()
        }.getOrNull()?.takeIf { it.exists() }?.toChatInfo()
        val count = fresh?.memberIds?.size ?: (before + 1)
        val realTitle = fresh?.title?.takeIf { it.isNotBlank() } ?: title
        val realType = fresh?.type?.takeIf { it.isNotBlank() } ?: type

        val joined = mapOf(
            "chatId" to chatId,
            "peerUid" to "",
            "peerName" to realTitle,
            "chatType" to realType,
            "title" to realTitle,
            "memberCount" to count,
            "lastText" to "",
            "lastSenderId" to "",
            "lastSenderName" to "",
            "unread" to 0,
            "updatedAt" to Timestamp.now()
        )
        summaryRef(uid, chatId).set(joined, SetOptions.merge()).await()
        runCatching {
            firestore.collection(LINKS).document(link)
                .set(mapOf("memberCount" to count), SetOptions.merge()).await()
        }
        chatCache.remove(chatId)
        chatId
    }

    /** چند نفر را به گروه یا کانال اضافه می‌کند. فقط سازنده و مدیرها. */
    suspend fun addMembers(chatId: String, people: List<UserProfile>): Result<Unit> = runCatching {
        val info = requireManager(chatId)
        val fresh = people.map { it.uid }.filter { it.isNotBlank() && it !in info.memberIds }.distinct()
        if (fresh.isEmpty()) return@runCatching
        val all = info.memberIds + fresh
        require(all.size <= MAX_MEMBERS) { "یک گفت‌وگو بیشتر از ۵۰۰ عضو نمی‌گیرد" }
        firestore.collection(CHATS).document(chatId)
            .set(mapOf("memberIds" to all), SetOptions.merge()).await()
        val now = Timestamp.now()
        val batch = firestore.batch()
        fresh.forEach { member ->
            batch.set(
                summaryRef(member, chatId),
                mapOf(
                    "chatId" to chatId,
                    "peerUid" to "",
                    "peerName" to info.title,
                    "chatType" to info.type,
                    "title" to info.title,
                    "memberCount" to all.size,
                    "lastText" to "",
                    "lastSenderId" to "",
                    "lastSenderName" to "",
                    "unread" to 0,
                    "updatedAt" to now
                ),
                SetOptions.merge()
            )
        }
        info.memberIds.forEach { member ->
            batch.set(summaryRef(member, chatId), mapOf("memberCount" to all.size), SetOptions.merge())
        }
        batch.commit().await()
        chatCache[chatId] = info.copy(memberIds = all)
    }

    /**
     * یک عضو را بیرون می‌اندازد. فقط سازنده؛ مدیرها عضو اضافه می‌کنند ولی کسی را
     * بیرون نمی‌اندازند. خود سازنده را هم نمی‌شود حذف کرد.
     */
    suspend fun removeMember(chatId: String, memberUid: String): Result<Unit> = runCatching {
        val me = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = chatInfoOf(chatId) ?: error("این گفت‌وگو پیدا نشد")
        require(me == info.ownerId) { "فقط سازنده می‌تواند عضوی را حذف کند" }
        require(memberUid != info.ownerId) { "سازنده را نمی‌شود حذف کرد" }
        dropMember(info, memberUid)
    }

    /** خودش گروه یا کانال را ترک می‌کند. سازنده نمی‌تواند ترک کند، فقط حذفش می‌کند. */
    suspend fun leaveChat(chatId: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = chatInfoOf(chatId) ?: error("این گفت‌وگو پیدا نشد")
        require(uid != info.ownerId) { "سازنده نمی‌تواند ترک کند؛ گروه را حذف کن" }
        dropMember(info, uid)
    }

    /** مدیر کردن یا برداشتن مدیریت یک عضو. فقط سازنده. */
    suspend fun setAdmin(chatId: String, memberUid: String, admin: Boolean): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = chatInfoOf(chatId) ?: error("این گفت‌وگو پیدا نشد")
        require(uid == info.ownerId) { "فقط سازنده مدیر تعیین می‌کند" }
        require(memberUid in info.memberIds) { "این نفر عضو نیست" }
        require(memberUid != info.ownerId) { "سازنده همیشه مدیر است" }
        val admins = if (admin) (info.adminIds + memberUid).distinct() else info.adminIds - memberUid
        firestore.collection(CHATS).document(chatId)
            .set(mapOf("adminIds" to admins), SetOptions.merge()).await()
        chatCache[chatId] = info.copy(adminIds = admins)
    }

    /**
     * گروه یا کانال را برای همه پاک می‌کند: ردیف فهرست هر عضو و خود سند. پیام‌ها
     * هم یکی‌یکی پاک می‌شوند. فقط سازنده.
     */
    suspend fun deleteChat(chatId: String): Result<Unit> = runCatching {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = chatInfoOf(chatId) ?: error("این گفت‌وگو پیدا نشد")
        require(uid == info.ownerId) { "فقط سازنده می‌تواند حذف کند" }
        // لینک عمومی آزاد می‌شود تا گروه یا کانال بعدی بتواند همان نام کاربری را بگیرد.
        if (info.link.isNotBlank()) {
            runCatching { firestore.collection(LINKS).document(info.link).delete().await() }
        }
        val messages = firestore.collection(CHATS).document(chatId).collection("messages")
            .get().await().documents
        messages.chunked(400).forEach { part ->
            val batch = firestore.batch()
            part.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
        val batch = firestore.batch()
        info.memberIds.forEach { member -> batch.delete(summaryRef(member, chatId)) }
        batch.commit().await()
        firestore.collection(CHATS).document(chatId).delete().await()
        chatCache.remove(chatId)
    }

    /**
     * عضو را از سند گفت‌وگو و فهرست خودش برمی‌دارد.
     *
     * شمار اعضای ردیف بقیه فقط وقتی درست می‌شود که کاری که این را اجرا می‌کند هنوز
     * عضو باشد، یعنی وقتی سازنده کسی را بیرون می‌اندازد. وقتی خود عضو بیرون می‌رود
     * دیگر عضو نیست و قوانین نوشتن روی ردیف دیگران را رد می‌کنند؛ آن‌جا فقط ردیف
     * خودش پاک می‌شود و هدر گروه شمار اعضا را از خود سند زنده می‌خواند.
     */
    private suspend fun dropMember(info: ChatInfo, memberUid: String) {
        val rest = info.memberIds - memberUid
        val admins = info.adminIds - memberUid
        firestore.collection(CHATS).document(info.chatId)
            .set(mapOf("memberIds" to rest, "adminIds" to admins), SetOptions.merge()).await()
        val iAmStillMember = currentUid() in rest
        val batch = firestore.batch()
        batch.delete(summaryRef(memberUid, info.chatId))
        if (iAmStillMember) {
            rest.forEach { member ->
                batch.set(summaryRef(member, info.chatId), mapOf("memberCount" to rest.size), SetOptions.merge())
            }
        }
        batch.commit().await()
        chatCache[info.chatId] = info.copy(memberIds = rest, adminIds = admins)
    }

    /** سند گفت‌وگو را می‌دهد، به شرط آن‌که من سازنده یا مدیرش باشم. */
    private suspend fun requireManager(chatId: String): ChatInfo {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val info = chatInfoOf(chatId) ?: error("این گفت‌وگو پیدا نشد")
        require(info.isMany) { "این یک گروه یا کانال نیست" }
        require(uid == info.ownerId || uid in info.adminIds) { "فقط سازنده و مدیرها اجازه دارند" }
        return info
    }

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
        val senderName = newest?.getString("senderName").orEmpty()
        val at = newest?.getTimestamp("createdAt")
        val batch = firestore.batch()
        batch.update(
            chatRef,
            mapOf(
                "lastText" to preview,
                "lastSenderId" to sender,
                "lastSenderName" to senderName,
                "updatedAt" to (at ?: Timestamp.now())
            )
        )
        members.forEach { member ->
            batch.set(
                summaryRef(member, chatRef.id),
                mapOf(
                    "lastText" to preview,
                    "lastSenderId" to sender,
                    "lastSenderName" to senderName
                ),
                SetOptions.merge()
            )
        }
        batch.commit().await()
    }

    /**
     * پیام را می‌نویسد و ردیف فهرست همه‌ی اعضا را هم‌زمان به‌روز می‌کند.
     *
     * در گروه و کانال، ردیف هر عضو با شمارنده‌ی «خوانده‌نشده»ی خودش نوشته می‌شود؛
     * برای همین یک پیام در گروه برای همه‌ی اعضا یک‌جا می‌رسد، نه فقط برای یک نفر.
     * نام فرستنده کنار پیام ذخیره می‌شود تا در گروه بالای حباب دیده شود.
     */
    private suspend fun sendMessage(
        chatId: String,
        peerUid: String,
        peerName: String,
        message: Map<String, Any>,
        preview: String,
        onFailure: (Throwable) -> Unit
    ) {
        val uid = currentUid() ?: error("وارد حساب نشده‌ای")
        val now = Timestamp.now()
        val myName = myDisplayNameBlocking(uid)
        val chatRef = firestore.collection(CHATS).document(chatId)
        val messageRef = chatRef.collection(MESSAGES).document()
        val info = chatInfoOf(chatId)
        val many = info != null && info.isMany

        val batch = firestore.batch()
        batch.set(
            messageRef,
            message + mapOf("senderId" to uid, "senderName" to myName, "createdAt" to now)
        )
        batch.update(
            chatRef,
            mapOf(
                "lastText" to preview,
                "lastSenderId" to uid,
                "lastSenderName" to myName,
                "updatedAt" to now
            )
        )
        if (info != null && many) {
            val members = info.memberIds.distinct()
            members.forEach { member ->
                batch.set(
                    summaryRef(member, chatId),
                    summary(chatId, "", info.title, preview, uid, now, if (member == uid) 0 else FieldValue.increment(1))
                        + manyRow(info),
                    SetOptions.merge()
                )
            }
        } else {
            batch.set(
                summaryRef(uid, chatId),
                summary(chatId, peerUid, peerName, preview, uid, now, 0) +
                    mapOf("lastSenderName" to myName),
                SetOptions.merge()
            )
            batch.set(
                summaryRef(peerUid, chatId),
                summary(chatId, uid, myName, preview, uid, now, FieldValue.increment(1)) +
                    mapOf("lastSenderName" to myName),
                SetOptions.merge()
            )
        }
        // Not awaited on purpose: the local cache already has the message.
        batch.commit().addOnFailureListener(onFailure)
    }

    /** فیلدهای اضافه‌ی ردیف فهرست برای گروه و کانال، تا ردیف نام و نوعش را بداند. */
    private fun manyRow(info: ChatInfo): Map<String, Any> {
        val row = mutableMapOf<String, Any>(
            "chatType" to info.type,
            "title" to info.title,
            "memberCount" to info.memberIds.size
        )
        info.photoUrl?.let { row["photoUrl"] = it }
        return row
    }

    /** سند گفت‌وگو از کش، و اگر نبود یک‌بار از Firestore. */
    private suspend fun chatInfoOf(chatId: String): ChatInfo? {
        chatCache[chatId]?.let { return it }
        val info = runCatching {
            firestore.collection(CHATS).document(chatId).get().await()
        }.getOrNull()?.takeIf { it.exists() }?.toChatInfo()
        if (info != null) chatCache[chatId] = info
        return info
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

    /**
     * گروه و کانال‌هایی که هر حساب تازه از اول عضوشان است. لینک‌ها همان چیزی است که
     * سازنده موقع ساختن انتخاب کرده؛ اگر یکی نبود، بی‌صدا رد می‌شود.
     */
    suspend fun joinDefaults() {
        DEFAULT_LINKS.forEach { link -> runCatching { joinByLink(link) } }
    }

    companion object {
        /** لینک گروه و کانال پیش‌فرض هر کاربر تازه. */
        val DEFAULT_LINKS = listOf("hamgapchat", "hamgap")

        const val CHATS = "chats"
        /** لینک‌های عمومی گروه و کانال؛ سند جدا تا کاربر غیرعضو هم بتواند بازش کند. */
        const val LINKS = "links"
        const val MESSAGES = "messages"
        const val MY_CHATS = "chats"

        /** پیش‌نمایش ردیف تماس در فهرست گفت‌وگوها. */
        const val CALL_PREVIEW = "📞 تماس صوتی"

        /** سقف مدت تماس که در پیام ذخیره می‌شود (۲۴ ساعت)؛ قوانین هم همین را می‌پذیرند. */
        const val MAX_CALL_MS = 86_400_000L

        /** بلندترین نام گروه یا کانال؛ قوانین هم همین سقف را بازرسی می‌کنند. */
        const val MAX_MEMBERS = 500
        const val MAX_TITLE = 120

        /** بلندترین توضیح گروه یا کانال؛ قوانین هم همین سقف را بازرسی می‌کنند. */
        const val MAX_DESCRIPTION = 500
    }
}
