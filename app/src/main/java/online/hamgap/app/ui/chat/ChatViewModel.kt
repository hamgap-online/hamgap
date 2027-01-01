package online.hamgap.app.ui.chat

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.GroupInfo
import online.hamgap.app.data.isGroupId
import kotlinx.coroutines.flow.flowOf
import online.hamgap.app.data.ListState
import online.hamgap.app.data.Message
import online.hamgap.app.data.NetworkFailure
import online.hamgap.app.data.Outbox
import online.hamgap.app.data.OutboxItem
import online.hamgap.app.data.UserProfile
import online.hamgap.app.util.FilePicker
import online.hamgap.app.util.readHiddenMessages
import online.hamgap.app.util.writeHiddenMessages
import online.hamgap.app.util.readClearedAt
import online.hamgap.app.util.writeClearedAt
import online.hamgap.app.util.VoiceWave
import online.hamgap.app.util.ImageCompressor
import online.hamgap.app.util.lastSeenLabel
import java.io.File
import java.util.Date

/** What the screen draws: rows newest first, plus loading/error. */
data class ChatUi(
    val rows: List<ChatRow> = emptyList(),
    val hasMessages: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null
)

class ChatViewModel(
    private val chatId: String,
    private val peerUid: String
) : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository
    private val userRepository = ServiceLocator.userRepository

    val isGroup = isGroupId(chatId)

    /** نام و اعضای گروه؛ برای گفت‌وگوی دو نفره همیشه null است. */
    val group: StateFlow<GroupInfo?> =
        (if (isGroup) chatRepository.observeGroup(chatId) else flowOf(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** نام اعضا برای نوشتن بالای پیام‌های گروه. */
    val profiles = userRepository.profiles

    val myUid: String? get() = chatRepository.currentUid()

    private val messages = chatRepository.observeMessages(chatId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    private val peerRead = chatRepository.observeReadMarks(chatId)
        // در گروه: تازه‌ترین زمانی که یکی از بقیه چت را دیده است.
        .map { marks ->
            if (isGroup) marks.filterKeys { it != myUid }.values.maxOrNull() else marks[peerUid]
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * پیام‌هایی که کاربر همین حالا فرستاده ولی فایلشان هنوز آپلود نشده.
     *
     * کارتشان بلافاصله در چت دیده می‌شود (با ساعت «در حال ارسال») و تا وقتی نسخه‌ی
     * واقعی از Firestore برسد همان‌جا می‌ماند؛ پس ارسال دیگر منتظر آپلود نمی‌ماند.
     */
    private val _outbox = MutableStateFlow<List<Message>>(emptyList())

    /** شناسه‌ی کارت موقت → کاری که همان کارت را دوباره می‌فرستد. */
    private val retries = HashMap<String, () -> Unit>()

    private val appContext: Context = ServiceLocator.appContext
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    /**
     * پیام‌هایی که کاربر فقط روی همین گوشی پنهان کرده است. پیام خودش واقعاً پاک
     * می‌شود، ولی پیام طرف مقابل تغییرناپذیر است و تنها راه، پنهان‌کردن محلی است.
     */
    private val _hidden = MutableStateFlow(readHiddenMessages(appContext, chatId))

    private var localSeq = 0

    /** مرز پاک‌کردن تاریخچه و متن جستجو (null یعنی جستجو بسته است). */
    private data class Filter(val clearedAt: Long, val query: String?)

    private val _filter = MutableStateFlow(Filter(readClearedAt(appContext, chatId), null))

    fun search(query: String?) {
        _filter.value = _filter.value.copy(query = query)
    }

    fun clearHistory() {
        val now = System.currentTimeMillis()
        writeClearedAt(appContext, chatId, now)
        _filter.value = _filter.value.copy(clearedAt = now)
        viewModelScope.launch { chatRepository.clearPreview(chatId) }
    }

    fun deleteChat(onDone: () -> Unit) {
        writeClearedAt(appContext, chatId, System.currentTimeMillis())
        // منتظر سرور نمی‌مانیم تا بدون اینترنت هم صفحه بسته شود.
        chatRepository.removeFromMyList(chatId)
        onDone()
    }

    val ui: StateFlow<ChatUi> = combine(messages, peerRead, _outbox, _hidden, _filter) { state, read, outbox, hidden, filter ->
        val query = filter.query?.trim().orEmpty()
        val visible = (state.items + outbox).filter {
            it.id !in hidden &&
                (it.createdAt?.time ?: Long.MAX_VALUE) > filter.clearedAt &&
                (query.isEmpty() || it.text.contains(query, ignoreCase = true) ||
                    it.fileName.contains(query, ignoreCase = true))
        }
        ChatUi(
            rows = buildRows(visible, myUid, read),
            hasMessages = visible.isNotEmpty(),
            loading = state.loading,
            error = state.error
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUi())

    val peer: StateFlow<UserProfile?> = userRepository.observeProfile(peerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }

    /** "آنلاین" or "آخرین بازدید ..." for the header; empty when unknown or hidden. */
    val presence: StateFlow<String> = combine(peer, ticker, group) { profile, _, info ->
        if (info != null) "${info.members.size} عضو"
        else if (profile == null) "" else lastSeenLabel(profile.lastSeen, profile.hideLastSeen, profile.isOnline)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val online: StateFlow<Boolean> = combine(peer, ticker) { profile, _ -> profile?.isOnline == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _uploading = MutableStateFlow(0)
    val uploading: StateFlow<Int> = _uploading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val visible = MutableStateFlow(false)
    private var lastMarkedId: String? = null

    init {
        userRepository.watch(peerUid)
        if (isGroup) viewModelScope.launch {
            group.collect { info -> info?.members?.forEach(userRepository::watch) }
        }
        viewModelScope.launch { restore() }
        watchNetwork()
        viewModelScope.launch {
            combine(messages, visible) { state, shown -> state to shown }.collect { (state, shown) ->
                if (!shown) return@collect
                val newest = state.items.lastOrNull { it.senderId != myUid } ?: return@collect
                if (newest.id != lastMarkedId) {
                    lastMarkedId = newest.id
                    chatRepository.markRead(chatId)
                }
            }
        }
    }

    /** The screen reports whether it is resumed; read marks are only written while it is. */
    fun setVisible(value: Boolean) {
        visible.value = value
    }

    /**
     * پیام خودم را برای هر دو طرف پاک می‌کند.
     *
     * کارت در حال ارسال هنوز روی سرور نیست، پس فقط از صف محلی برداشته می‌شود.
     */
    fun deleteMessage(id: String) {
        if (id.startsWith(LOCAL_PREFIX)) {
            dropPending(id)
            return
        }
        viewModelScope.launch {
            chatRepository.deleteMessage(chatId, id)
                .onFailure { _error.value = Errors.firestore(it) }
        }
    }

    /** پیام طرف مقابل فقط روی همین گوشی پنهان می‌شود؛ نسخه‌ی او دست نمی‌خورد. */
    fun hideMessage(id: String) {
        val next = _hidden.value + id
        _hidden.value = next
        writeHiddenMessages(appContext, chatId, next)
    }

    fun send(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val peerName = peer.value?.displayName.orEmpty()
            chatRepository.sendText(chatId, peerUid, peerName, text) { failure ->
                _error.value = Errors.firestore(failure)
            }.exceptionOrNull()?.let { _error.value = Errors.firestore(it) }
        }
    }

    /** یک کارت موقت در چت می‌گذارد و شناسه‌اش را برمی‌گرداند. */
    private fun addPending(message: Message): String {
        val id = LOCAL_PREFIX + (++localSeq)
        _outbox.value = _outbox.value + message.copy(id = id, pending = true, createdAt = Date())
        return id
    }

    private fun updatePending(id: String, change: (Message) -> Message) {
        _outbox.value = _outbox.value.map { if (it.id == id) change(it) else it }
    }

    private fun dropPending(id: String) {
        _outbox.value = _outbox.value.filterNot { it.id == id }
    }

    /**
     * یک آپلود را اجرا می‌کند و درصدش را روی همان کارت می‌نویسد؛ مثل واتساپ.
     *
     * اول خودش تلاش می‌کند: اگر اینترنت نبود، [AUTO_RETRIES] بار دیگر با فاصله امتحان
     * می‌کند. اگر باز هم نشد، کارت برداشته نمی‌شود و همان‌جا می‌ماند با آیکن تلاش
     * مجدد ([failed]) تا کاربر با یک ضربه دوباره بفرستد. فقط خطای برگشت‌ناپذیر (فایل
     * خوانده نشد یا خیلی بزرگ بود) کارت را برمی‌دارد.
     *
     * [block] خطای برگشت‌ناپذیر را به‌صورت متن برمی‌گرداند و خطای شبکه را
     * [NetworkFailure] پرتاب می‌کند.
     */
    private fun runUpload(localId: String, block: suspend ((Float) -> Unit) -> String?) {
        viewModelScope.launch {
            // تلاش خودکار، بازگشت اینترنت و ضربه‌ی کاربر می‌توانند هم‌زمان سراغ یک کارت
            // بیایند؛ بی این نگهبان یک فایل دو بار می‌رفت.
            if (!Outbox.claim(localId)) return@launch
            _uploading.value += 1
            var sent = false
            var permanent = false
            try {
                var attempt = 0
                while (true) {
                    try {
                        val fatal = block { fraction -> setProgress(localId, fraction) }
                        if (fatal != null) {
                            permanent = true
                            _error.value = online.hamgap.app.data.Errors.clean(fatal)
                        } else {
                            sent = true
                        }
                        break
                    } catch (failure: NetworkFailure) {
                        if (attempt >= AUTO_RETRIES) {
                            _error.value = online.hamgap.app.data.Errors.friendly(failure)
                            break
                        }
                        attempt++
                        setProgress(localId, 0f)
                        delay(AUTO_RETRY_DELAY_MS * attempt)
                    }
                }
            } finally {
                Outbox.release(localId)
                _uploading.value -= 1
                if (sent) {
                    withContext(Dispatchers.IO) { Outbox.remove(appContext, localId) }
                    setProgress(localId, 1f)
                    // کمی صبر تا نسخه‌ی واقعی از Firestore برسد و کارت نپرد.
                    delay(500)
                    retries.remove(localId)
                    dropPending(localId)
                } else if (permanent) {
                    withContext(Dispatchers.IO) { Outbox.remove(appContext, localId) }
                    retries.remove(localId)
                    dropPending(localId)
                } else {
                    // اینترنت نبود یا کار نیمه‌کاره ماند: کارت و فایلش می‌مانند.
                    updatePending(localId) { it.copy(failed = true, progress = 0f) }
                }
            }
        }
    }

    /** درصد ارسال؛ فقط وقتی یک درصد کامل عوض شود تا لیست بی‌دلیل بازسازی نشود. */
    private fun setProgress(localId: String, fraction: Float) {
        val next = fraction.coerceIn(0f, 1f)
        val current = _outbox.value.firstOrNull { it.id == localId } ?: return
        if (kotlin.math.abs(next - current.progress) < 0.01f && next < 1f) return
        updatePending(localId) { it.copy(progress = next) }
    }

    /** دکمه‌ی تلاش مجدد روی کارت. */
    fun retry(localId: String) {
        retries[localId]?.invoke()
    }

    fun sendImage(context: Context, uri: Uri) {
        // عکس همان لحظه از حافظه‌ی گوشی نشان داده می‌شود، بعد فشرده و ذخیره می‌شود.
        val localId = addPending(
            Message(
                senderId = myUid.orEmpty(),
                type = Message.TYPE_IMAGE,
                imageUrl = uri.toString()
            )
        )
        enqueue(localId) {
            val image = withContext(Dispatchers.IO) { ImageCompressor.compress(context, uri) }
            if (image == null) {
                _error.value = "عکس خوانده نشد، یکی دیگر انتخاب کن"
                return@enqueue null
            }
            save(
                localId = localId,
                type = Message.TYPE_IMAGE,
                fileName = "hamgap-$localId.jpg",
                mime = "image/jpeg",
                width = image.width,
                height = image.height,
                bytes = image.bytes
            )
        }
    }

    /**
     * One attach button for everything: a picked photo keeps its nice bubble, any other file
     * becomes a file card. The picker takes every mime type, so nothing is filtered out.
     */
    fun sendAttachment(context: Context, uri: Uri) {
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.startsWith("image/")) {
            sendImage(context, uri)
            return
        }
        // کارت فایل با نام و حجمش همان لحظه می‌نشیند؛ خواندن و ذخیره بعدش انجام می‌شود.
        val meta = runCatching { FilePicker.describe(context, uri) }.getOrNull()
        val localId = addPending(
            Message(
                senderId = myUid.orEmpty(),
                type = Message.TYPE_FILE,
                fileUrl = uri.toString(),
                fileName = meta?.name.orEmpty(),
                fileSize = meta?.size?.coerceAtLeast(0L) ?: 0L,
                mime = meta?.mime ?: mime
            )
        )
        enqueue(localId) {
            val file = withContext(Dispatchers.IO) { FilePicker.read(context, uri) }
                .getOrElse {
                    _error.value = online.hamgap.app.data.Errors.friendly(it, FilePicker.READ_FAILED)
                    return@enqueue null
                }
            save(
                localId = localId,
                type = Message.TYPE_FILE,
                fileName = file.name,
                mime = file.mime,
                bytes = file.bytes
            )
        }
    }

    /** ویدیوی انتخاب‌شده از گالری؛ مثل فایل می‌رود ولی کارتش پخش‌کننده دارد. */
    fun sendVideo(context: Context, uri: Uri) {
        val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "video/mp4" }
        val meta = runCatching { FilePicker.describe(context, uri) }.getOrNull()
        val localId = addPending(
            Message(
                senderId = myUid.orEmpty(),
                type = Message.TYPE_VIDEO,
                fileUrl = uri.toString(),
                fileName = meta?.name.orEmpty(),
                fileSize = meta?.size?.coerceAtLeast(0L) ?: 0L,
                mime = mime
            )
        )
        enqueue(localId) {
            val file = withContext(Dispatchers.IO) { FilePicker.read(context, uri) }
                .getOrElse {
                    _error.value = online.hamgap.app.data.Errors.friendly(it, FilePicker.READ_FAILED)
                    return@enqueue null
                }
            save(
                localId = localId,
                type = Message.TYPE_VIDEO,
                fileName = file.name,
                mime = file.mime,
                bytes = file.bytes
            )
        }
    }

    /** A recorded voice note goes through the same upload path as any other file. */
    fun sendVoice(file: File) {
        val localId = addPending(
            Message(
                senderId = myUid.orEmpty(),
                type = Message.TYPE_VOICE,
                fileUrl = file.absolutePath,
                fileName = file.name,
                mime = "audio/mp4"
            )
        )
        enqueue(localId) {
            val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
            if (bytes == null || bytes.isEmpty()) {
                _error.value = FilePicker.READ_FAILED
                return@enqueue null
            }
            if (bytes.size > FilePicker.MAX_BYTES) {
                _error.value = FilePicker.TOO_LARGE
                return@enqueue null
            }
            val info = withContext(Dispatchers.Default) { VoiceWave.analyze(file, 0L) }
            save(
                localId = localId,
                type = Message.TYPE_VOICE,
                fileName = "voice-" + System.currentTimeMillis() + ".m4a",
                mime = "audio/mp4",
                durationMs = info.durationMs,
                waveform = info.waveform,
                bytes = bytes
            )
        }
    }

    /**
     * کارت را می‌سازد، فایل را روی حافظه‌ی اپ ذخیره می‌کند و ارسال را شروع می‌کند.
     *
     * ذخیره پیش از ارسال است تا با خروج از چت یا بستن اپ فایل گم نشود؛ بعد از آن
     * هر تلاشی (خودکار، ضربه‌ی کاربر، بازگشت اینترنت) از همان نسخه‌ی ذخیره‌شده می‌فرستد.
     * اگر [prepare] خطای برگشت‌ناپذیر بدهد (`null`)، کارت برداشته می‌شود.
     */
    private fun enqueue(localId: String, prepare: suspend () -> OutboxItem?) {
        viewModelScope.launch {
            val item = runCatching { prepare() }.getOrNull()
            if (item == null) {
                retries.remove(localId)
                dropPending(localId)
                return@launch
            }
            // نسخه‌ی محلی برای نمایش: عکس بعد از بازگشت هم دیده می‌شود.
            updatePending(localId) {
                it.copy(
                    imageUrl = if (it.type == Message.TYPE_IMAGE) item.localUri else it.imageUrl,
                    fileUrl = if (it.type == Message.TYPE_IMAGE) it.fileUrl else item.localUri,
                    fileName = item.fileName.ifBlank { it.fileName },
                    fileSize = item.size,
                    mime = item.mime,
                    imageWidth = item.width,
                    imageHeight = item.height,
                    durationMs = item.durationMs,
                    waveform = item.waveform
                )
            }
            retries[localId] = { resend(localId) }
            runUpload(localId) { fraction -> sendStored(localId, fraction) }
        }
    }

    /** فایل آماده‌شده را روی حافظه‌ی اپ می‌نویسد و ردیف صف را برمی‌گرداند. */
    private suspend fun save(
        localId: String,
        type: String,
        fileName: String,
        mime: String,
        width: Int = 0,
        height: Int = 0,
        durationMs: Long = 0L,
        waveform: List<Int> = emptyList(),
        bytes: ByteArray
    ): OutboxItem = withContext(Dispatchers.IO) {
        Outbox.save(
            appContext,
            OutboxItem(
                localId = localId,
                chatId = chatId,
                peerUid = peerUid,
                peerName = peer.value?.displayName.orEmpty(),
                senderId = myUid.orEmpty(),
                type = type,
                fileName = fileName,
                mime = mime,
                width = width,
                height = height,
                durationMs = durationMs,
                waveform = waveform,
                size = bytes.size.toLong(),
                createdAt = System.currentTimeMillis(),
                bytesFile = ""
            ),
            bytes
        )
    }

    /**
     * پیوست ذخیره‌شده را می‌فرستد. هیچ‌جا به فایل گالری یا Uri وابسته نیست، پس از
     * دفعه‌ی دوم به بعد (حتی پس از باز شدن دوباره‌ی اپ) هم کار می‌کند.
     */
    private suspend fun sendStored(localId: String, onProgress: (Float) -> Unit): String? {
        val item = withContext(Dispatchers.IO) { Outbox.find(appContext, localId) }
            ?: return null
        val bytes = withContext(Dispatchers.IO) {
            runCatching { File(item.bytesFile).readBytes() }.getOrNull()
        }
        if (bytes == null || bytes.isEmpty()) {
            withContext(Dispatchers.IO) { Outbox.remove(appContext, localId) }
            return FilePicker.READ_FAILED
        }
        val peerName = peer.value?.displayName.orEmpty()
        val onFailure: (Throwable) -> Unit = { error -> _error.value = Errors.firestore(error) }
        val result = when (item.type) {
            Message.TYPE_IMAGE -> chatRepository.sendImage(
                chatId, peerUid, peerName, bytes, item.width, item.height,
                onProgress = onProgress, onFailure = onFailure
            )
            Message.TYPE_VOICE -> chatRepository.sendVoice(
                chatId, peerUid, peerName, bytes, item.fileName, item.mime,
                item.durationMs, item.waveform, onProgress = onProgress, onFailure = onFailure
            )
            Message.TYPE_VIDEO -> chatRepository.sendVideo(
                chatId, peerUid, peerName, bytes, item.fileName, item.mime,
                onProgress = onProgress, onFailure = onFailure
            )
            else -> chatRepository.sendFile(
                chatId, peerUid, peerName, bytes, item.fileName, item.mime,
                onProgress = onProgress, onFailure = onFailure
            )
        }
        return result.fatalMessage()
    }

    /** کارت‌های ذخیره‌شده‌ی همین چت را برمی‌گرداند؛ با بازگشت اینترنت خودکار می‌روند. */
    private suspend fun restore() {
        val saved = withContext(Dispatchers.IO) { Outbox.list(appContext, chatId) }
        if (saved.isEmpty()) return
        val known = _outbox.value.map { it.id }.toSet()
        val restored = saved.filterNot { it.localId in known }
        if (restored.isEmpty()) return
        restored.forEach { item -> retries[item.localId] = { resend(item.localId) } }
        _outbox.value = _outbox.value + restored.map { it.toMessage() }
        // بی اینترنت، تلاش خودکار فقط چند ثانیه صبر بی‌فایده است؛ کارت می‌ماند و
        // با برگشتن اینترنت خودش می‌رود.
        if (hasNetwork()) retryWaiting()
    }

    /** دوباره فرستادن کارتی که ارسالش شکست خورده (یا از دفعه‌ی قبل مانده). */
    private fun resend(localId: String) {
        updatePending(localId) { it.copy(failed = false, progress = 0f) }
        runUpload(localId) { fraction -> sendStored(localId, fraction) }
    }

    /** پیام‌هایی که منتظر اینترنت مانده‌اند؛ یکی‌یکی و با کمی فاصله. */
    private fun retryWaiting() {
        val waiting = _outbox.value.filter { it.failed }.map { it.id }
        waiting.forEachIndexed { index, id ->
            viewModelScope.launch {
                if (index > 0) delay(index * 400L)
                val card = _outbox.value.firstOrNull { it.id == id } ?: return@launch
                if (card.failed) resend(id)
            }
        }
    }

    /** اینترنت فعال هست یا نه، تا تلاش بی‌فایده نکنیم. */
    private fun hasNetwork(): Boolean {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(active) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** اینترنت که برگشت، صف دوباره راه می‌افتد؛ لازم نیست کاربر کاری کند. */
    private fun watchNetwork() {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModelScope.launch { retryWaiting() }
            }
        }
        networkCallback = callback
        runCatching { manager.registerDefaultNetworkCallback(callback) }
    }

    override fun onCleared() {
        networkCallback?.let { callback ->
            val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { manager?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        super.onCleared()
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
        /** چند بار خودکار دوباره امتحان کن پیش از آنکه دکمه‌ی تلاش مجدد بیاید. */
        private const val AUTO_RETRIES = 2

        /** فاصله‌ی تلاش‌ها؛ تلاش n‌ام n برابر صبر می‌کند (۳، ۶ ثانیه). */
        private const val AUTO_RETRY_DELAY_MS = 3_000L

        fun factory(chatId: String, peerUid: String) = viewModelFactory {
            initializer { ChatViewModel(chatId, peerUid) }
        }
    }
}

/**
 * نتیجه‌ی ارسال را برای [ChatViewModel.runUpload] آماده می‌کند: موفق یعنی `null`، خطای
 * شبکه دوباره پرتاب می‌شود تا تلاش خودکار و دکمه‌ی تلاش مجدد کار کند، و هر خطای دیگر
 * (فایل بزرگ، خراب، نبودن حساب) به‌صورت متنِ برگشت‌ناپذیر برمی‌گردد.
 */
private fun Result<Unit>.fatalMessage(): String? {
    val failure = exceptionOrNull() ?: return null
    if (failure is NetworkFailure) throw failure
    return online.hamgap.app.data.Errors.friendly(failure, Errors.firestore(failure))
}

/** پیشوند شناسه‌ی کارت‌های موقت؛ این‌ها هنوز روی سرور نیستند. */
private const val LOCAL_PREFIX = "local-"
