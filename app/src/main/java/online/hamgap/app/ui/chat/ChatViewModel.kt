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

    fun sendImage(context: Context, uri: Uri) {
        // عکس همان لحظه از حافظه‌ی گوشی نشان داده می‌شود، بعد فشرده و آپلود می‌شود.
        val localId = addPending(
            Message(
                senderId = myUid.orEmpty(),
                type = Message.TYPE_IMAGE,
                imageUrl = uri.toString()
            )
        )
        viewModelScope.launch {
            _uploading.value += 1
            var sent = false
            try {
                val image = withContext(Dispatchers.IO) { ImageCompressor.compress(context, uri) }
                if (image == null) {
                    _error.value = "عکس خوانده نشد، یکی دیگر انتخاب کن"
                    return@launch
                }
                updatePending(localId) {
                    it.copy(imageWidth = image.width, imageHeight = image.height)
                }
                val peerName = peer.value?.displayName.orEmpty()
                val failure = chatRepository.sendImage(
                    chatId, peerUid, peerName, image.bytes, image.width, image.height
                ) { error -> _error.value = Errors.firestore(error) }
                    .exceptionOrNull()
                if (failure != null) {
                    _error.value = failure.message ?: Errors.firestore(failure)
                } else {
                    sent = true
                }
            } finally {
                _uploading.value -= 1
                if (sent) {
                    // کمی صبر تا نسخه‌ی واقعی از Firestore برسد و کارت نپرد.
                    delay(500)
                }
                dropPending(localId)
            }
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
        viewModelScope.launch {
            _uploading.value += 1
            var sent = false
            try {
                val file = withContext(Dispatchers.IO) { FilePicker.read(context, uri) }
                    .getOrElse {
                        _error.value = it.message ?: FilePicker.READ_FAILED
                        return@launch
                    }
                updatePending(localId) {
                    it.copy(fileName = file.name, fileSize = file.bytes.size.toLong(), mime = file.mime)
                }
                val peerName = peer.value?.displayName.orEmpty()
                val failure = chatRepository.sendFile(
                    chatId, peerUid, peerName, file.bytes, file.name, file.mime
                ) { error -> _error.value = Errors.firestore(error) }
                    .exceptionOrNull()
                if (failure != null) {
                    _error.value = failure.message ?: Errors.firestore(failure)
                } else {
                    sent = true
                }
            } finally {
                _uploading.value -= 1
                if (sent) delay(500)
                dropPending(localId)
            }
        }
    }

    /** A recorded voice note goes through the same upload path as any other file. */
    fun sendVoice(file: File) {
        viewModelScope.launch {
            _uploading.value += 1
            try {
                val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
                if (bytes == null || bytes.isEmpty()) {
                    _error.value = FilePicker.READ_FAILED
                    return@launch
                }
                if (bytes.size > FilePicker.MAX_BYTES) {
                    _error.value = FilePicker.TOO_LARGE
                    return@launch
                }
                val name = "voice-" + System.currentTimeMillis() + ".m4a"
                val peerName = peer.value?.displayName.orEmpty()
                val info = withContext(Dispatchers.Default) {
                    VoiceWave.analyze(file, 0L)
                }
                chatRepository.sendVoice(
                    chatId, peerUid, peerName, bytes, name, "audio/mp4",
                    info.durationMs, info.waveform
                ) { failure -> _error.value = Errors.firestore(failure) }
                    .exceptionOrNull()?.let {
                        _error.value = it.message ?: Errors.firestore(it)
                    }
            } finally {
                _uploading.value -= 1
                withContext(Dispatchers.IO) { runCatching { file.delete() } }
            }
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
