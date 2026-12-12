package online.hamgap.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NewChatViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()

    private val _results = MutableStateFlow(ListState<UserProfile>(loading = false))
    val results = _results.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _opening = MutableStateFlow(false)
    val opening = _opening.asStateFlow()

    private val _openedChat = MutableStateFlow<Pair<String, String>?>(null)
    val openedChat = _openedChat.asStateFlow()

    init {
        viewModelScope.launch {
            _query.debounce(300).collectLatest { term ->
                if (term.isBlank()) {
                    _results.value = ListState(emptyList(), loading = false)
                    return@collectLatest
                }
                _results.value = ListState(emptyList(), loading = true)
                userRepository.search(term).fold(
                    onSuccess = { found ->
                        _results.value = ListState(found, loading = false)
                    },
                    onFailure = { failure ->
                        _results.value = ListState(
                            emptyList(),
                            loading = false,
                            error = Errors.firestore(failure)
                        )
                    }
                )
            }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun open(peer: UserProfile) {
        if (_opening.value) return
        viewModelScope.launch {
            _opening.value = true
            chatRepository.openDirectChat(peer).fold(
                onSuccess = { chatId -> _openedChat.value = chatId to peer.uid },
                onFailure = { _error.value = Errors.firestore(it) }
            )
            _opening.value = false
        }
    }

    fun consumeOpenedChat() {
        _openedChat.value = null
    }

    fun clearError() {
        _error.value = null
    }
}
