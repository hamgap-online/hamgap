package online.hamgap.app.ui.chat

import android.content.Context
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
import online.hamgap.app.data.ListState
import online.hamgap.app.data.Message
import online.hamgap.app.data.NetworkFailure
import online.hamgap.app.data.UserProfile
import online.hamgap.app.util.FilePicker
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

    private companion object {
        /** چند بار خودکار دوباره امتحان کن پیش از آنکه دکمه‌ی تلاش مجدد بیاید. */
        const val AUTO_RETRIES = 2

        /** فاصله‌ی تلاش‌ها؛ تلاش n‌ام n برابر صبر می‌کند (۳، ۶ ثانیه). */
        const val AUTO_RETRY_DELAY_MS = 3_000L
    }

    val myUid: String? get() = chatRepository.currentUid()

    private val messages = chatRepository.observeMessages(chatId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    private val peerRead = chatRepository.observeReadMarks(chatId)
        .map { it[peerUid] }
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

    private var localSeq = 0

    val ui: StateFlow<ChatUi> = combine(messages, peerRead, _outbox) { state, read, outbox ->
        ChatUi(
            rows = buildRows(state.items + outbox, myUid, read),
            hasMessages = state.items.isNotEmpty() || outbox.isNotEmpty(),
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
    val presence: StateFlow<String> = combine(peer, ticker) { profile, _ ->
        if (profile == null) "" else lastSeenLabel(profile.lastSeen, profile.hideLastSeen, profile.isOnline)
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
        val id = "local-" + (++localSeq)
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
                            _error.value = fatal
                        } else {
                            sent = true
                        }
                        break
                    } catch (failure: NetworkFailure) {
                        if (attempt >= AUTO_RETRIES) {
                            _error.value = failure.message
                            break
                        }
                        attempt++
                        setProgress(localId, 0f)
                        delay(AUTO_RETRY_DELAY_MS * attempt)
                    }
                }
            } finally {
                _uploading.value -= 1
                if (sent) {
                    setProgress(localId, 1f)
                    // کمی صبر تا نسخه‌ی واقعی از Firestore برسد و کارت نپرد.
                    delay(500)
                    retries.remove(localId)
                    dropPending(localId)
                } else if (permanent) {
                    retries.remove(localId)
                    dropPending(localId)
                } else {
                    // اینترنت نبود یا کار نیمه‌کاره ماند: کارت می‌ماند با تلاش مجدد.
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

    /** دوباره فرستادن کارتی که ارسالش شکست خورده. */
    fun retry(localId: String) {
        val action = retries[localId] ?: return
        updatePending(localId) { it.copy(failed = false, progress = 0f) }
        action()
    }

    fun sendImage(context: Context, uri: Uri) {
        // عکس همان لحظه از حافظه‌ی گوشی نشان داده می‌شود، بعد فشرده و آپلود می‌شود.
        val localId = addPending(
            Message(
                senderId = myUid.orEmpty(),
                type = Message.TYPE_IMAGE,
                imageUrl = uri.toString()
            )
        )
        retries[localId] = { uploadImage(localId, context, uri) }
        uploadImage(localId, context, uri)
    }

    private fun uploadImage(localId: String, context: Context, uri: Uri) {
        runUpload(localId) { onProgress ->
            val image = withContext(Dispatchers.IO) { ImageCompressor.compress(context, uri) }
                ?: return@runUpload "عکس خوانده نشد، یکی دیگر انتخاب کن"
            updatePending(localId) { it.copy(imageWidth = image.width, imageHeight = image.height) }
            val peerName = peer.value?.displayName.orEmpty()
            chatRepository.sendImage(
                chatId, peerUid, peerName, image.bytes, image.width, image.height,
                onProgress = onProgress
            ) { error -> _error.value = Errors.firestore(error) }
                .fatalMessage()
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
        // کارت فایل با نام و حجمش همان لحظه می‌نشیند؛ خواندن و آپلود بعدش انجام می‌شود.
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
        retries[localId] = { uploadFile(localId, context, uri) }
        uploadFile(localId, context, uri)
    }

    private fun uploadFile(localId: String, context: Context, uri: Uri) {
        runUpload(localId) { onProgress ->
            val file = withContext(Dispatchers.IO) { FilePicker.read(context, uri) }
                .getOrElse { return@runUpload it.message ?: FilePicker.READ_FAILED }
            updatePending(localId) {
                it.copy(fileName = file.name, fileSize = file.bytes.size.toLong(), mime = file.mime)
            }
            val peerName = peer.value?.displayName.orEmpty()
            chatRepository.sendFile(
                chatId, peerUid, peerName, file.bytes, file.name, file.mime,
                onProgress = onProgress
            ) { error -> _error.value = Errors.firestore(error) }
                .fatalMessage()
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
        retries[localId] = { uploadVideo(localId, context, uri) }
        uploadVideo(localId, context, uri)
    }

    private fun uploadVideo(localId: String, context: Context, uri: Uri) {
        runUpload(localId) { onProgress ->
            val file = withContext(Dispatchers.IO) { FilePicker.read(context, uri) }
                .getOrElse { return@runUpload it.message ?: FilePicker.READ_FAILED }
            if (file.bytes.size > FilePicker.MAX_BYTES) return@runUpload FilePicker.TOO_LARGE
            updatePending(localId) {
                it.copy(fileName = file.name, fileSize = file.bytes.size.toLong(), mime = file.mime)
            }
            val peerName = peer.value?.displayName.orEmpty()
            chatRepository.sendVideo(
                chatId, peerUid, peerName, file.bytes, file.name, file.mime,
                onProgress = onProgress
            ) { error -> _error.value = Errors.firestore(error) }
                .fatalMessage()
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
        retries[localId] = { uploadVoice(localId, file) }
        uploadVoice(localId, file)
    }

    private fun uploadVoice(localId: String, file: File) {
        runUpload(localId) { onProgress ->
            val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
            if (bytes == null || bytes.isEmpty()) return@runUpload FilePicker.READ_FAILED
            if (bytes.size > FilePicker.MAX_BYTES) return@runUpload FilePicker.TOO_LARGE
            val info = withContext(Dispatchers.Default) { VoiceWave.analyze(file, 0L) }
            updatePending(localId) {
                it.copy(
                    fileName = "voice-" + System.currentTimeMillis() + ".m4a",
                    fileSize = bytes.size.toLong(),
                    durationMs = info.durationMs,
                    waveform = info.waveform
                )
            }
            val peerName = peer.value?.displayName.orEmpty()
            chatRepository.sendVoice(
                chatId, peerUid, peerName, bytes, file.name, "audio/mp4",
                info.durationMs, info.waveform, onProgress = onProgress
            ) { error -> _error.value = Errors.firestore(error) }
                .fatalMessage()
        }
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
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
    return failure.message ?: Errors.firestore(failure)
}
