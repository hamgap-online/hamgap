package online.hamgap.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.ListState
import online.hamgap.app.data.Message
import online.hamgap.app.data.UserProfile

class ChatViewModel(
    private val chatId: String,
    private val peerUid: String
) : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository
    private val userRepository = ServiceLocator.userRepository

    val myUid: String? = chatRepository.currentUid()

    val messages: StateFlow<ListState<Message>> = chatRepository.observeMessages(chatId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    val peer: StateFlow<UserProfile?> = userRepository.observeProfile(peerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _sending = MutableStateFlow(false)
    val sending = _sending.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun send(text: String) {
        if (text.isBlank() || _sending.value) return
        viewModelScope.launch {
            _sending.value = true
            val peerName = peer.value?.displayName.orEmpty()
            val result = chatRepository.sendText(chatId, peerUid, peerName, text)
            _sending.value = false
            result.exceptionOrNull()?.let { _error.value = Errors.firestore(it) }
        }
    }

    fun sendImage(jpeg: ByteArray) {
        if (_sending.value) return
        viewModelScope.launch {
            _sending.value = true
            val peerName = peer.value?.displayName.orEmpty()
            val result = chatRepository.sendImage(chatId, peerUid, peerName, jpeg)
            _sending.value = false
            result.exceptionOrNull()?.let { _error.value = Errors.firestore(it) }
        }
    }

    fun reportError(message: String) {
        _error.value = message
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
