package online.hamgap.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile

/** Contacts tab: the people directory, narrowed down by the search box. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NewChatViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow(ListState<UserProfile>(loading = true))
    val results: StateFlow<ListState<UserProfile>> = _results.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _opening = MutableStateFlow(false)
    val opening: StateFlow<Boolean> = _opening.asStateFlow()

    private val _openedChat = MutableStateFlow<Pair<String, String>?>(null)
    val openedChat: StateFlow<Pair<String, String>?> = _openedChat.asStateFlow()

    init {
        viewModelScope.launch {
            // A blank box loads at once, typing waits 300 ms for the user to pause.
            _query.debounce { if (it.isBlank()) 0L else 300L }.collectLatest { term ->
                load(term)
            }
        }
    }

    private suspend fun load(term: String) {
        _results.value = _results.value.copy(loading = true, error = null)
        userRepository.search(term).fold(
            onSuccess = { found -> _results.value = ListState(found, loading = false) },
            onFailure = { failure ->
                _results.value = ListState(emptyList(), loading = false, error = Errors.firestore(failure))
            }
        )
    }

    fun refresh() {
        viewModelScope.launch { load(_query.value) }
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
                onFailure = { _error.value = it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it) }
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
