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
import online.hamgap.app.data.UserProfile
import online.hamgap.app.util.FilePicker
import online.hamgap.app.util.VoiceWave
import online.hamgap.app.util.ImageCompressor
import online.hamgap.app.util.lastSeenLabel
import java.io.File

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

    val ui: StateFlow<ChatUi> = combine(messages, peerRead) { state, read ->
        ChatUi(
            rows = buildRows(state.items, myUid, read),
            hasMessages = state.items.isNotEmpty(),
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

    fun sendImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uploading.value += 1
            try {
                val image = withContext(Dispatchers.IO) { ImageCompressor.compress(context, uri) }
                if (image == null) {
                    _error.value = "عکس خوانده نشد، یکی دیگر انتخاب کن"
                    return@launch
                }
                val peerName = peer.value?.displayName.orEmpty()
                chatRepository.sendImage(
                    chatId, peerUid, peerName, image.bytes, image.width, image.height
                ) { failure -> _error.value = Errors.firestore(failure) }
                    .exceptionOrNull()?.let { _error.value = it.message ?: Errors.firestore(it) }
            } finally {
                _uploading.value -= 1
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
        viewModelScope.launch {
            _uploading.value += 1
            try {
                val file = withContext(Dispatchers.IO) { FilePicker.read(context, uri) }
                    .getOrElse {
                        _error.value = it.message ?: FilePicker.READ_FAILED
                        return@launch
                    }
                val peerName = peer.value?.displayName.orEmpty()
                chatRepository.sendFile(
                    chatId, peerUid, peerName, file.bytes, file.name, file.mime
                ) { failure -> _error.value = Errors.firestore(failure) }
                    .exceptionOrNull()?.let {
                        _error.value = it.message ?: Errors.firestore(it)
                    }
            } finally {
                _uploading.value -= 1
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
