package online.hamgap.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.LinkTarget
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile

/**
 * Contacts tab. The directory is never listed: without a search it shows only people the user
 * already talks to, and typing finds one person by their number or people by their @username.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NewChatViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Username search results; only used while the box has text. */
    private val _results = MutableStateFlow(ListState<UserProfile>(items = emptyList(), loading = false))
    val results: StateFlow<ListState<UserProfile>> = _results.asStateFlow()

    /** گروه‌ها و کانال‌هایی که نام کاربری‌شان با متن جست‌وجو شروع می‌شود. */
    private val _channels = MutableStateFlow(ListState<LinkTarget>(items = emptyList(), loading = false))
    val channels: StateFlow<ListState<LinkTarget>> = _channels.asStateFlow()

    /** People from the user's own chats, freshest profile data first. */
    val myPeople: StateFlow<ListState<UserProfile>> = combine(
        chatRepository.observeChats(), userRepository.profiles
    ) { chats, profiles ->
        val people = chats.items.mapNotNull { chat ->
            if (chat.peerUid.isBlank()) return@mapNotNull null
            profiles[chat.peerUid]
                ?: UserProfile(uid = chat.peerUid, displayName = chat.peerName.ifBlank { "کاربر" })
        }.distinctBy { it.uid }
            .sortedBy { it.displayName.lowercase() }
        ListState(people, loading = chats.loading, error = chats.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _opening = MutableStateFlow(false)
    val opening: StateFlow<Boolean> = _opening.asStateFlow()

    private val _openedChat = MutableStateFlow<Pair<String, String>?>(null)
    val openedChat: StateFlow<Pair<String, String>?> = _openedChat.asStateFlow()

    init {
        viewModelScope.launch {
            myPeopleWatcher()
        }
        viewModelScope.launch {
            _query.debounce { if (it.isBlank()) 0L else 300L }.collectLatest { term -> load(term) }
        }
    }

    private suspend fun myPeopleWatcher() {
        chatRepository.observeChats().collect { state ->
            state.items.forEach { userRepository.watch(it.peerUid) }
        }
    }

    private suspend fun load(term: String) {
        if (term.trim().removePrefix("@").length < 2) {
            _results.value = ListState(emptyList(), loading = false)
            _channels.value = ListState(emptyList(), loading = false)
            return
        }
        _results.value = _results.value.copy(loading = true, error = null)
        _channels.value = _channels.value.copy(loading = true, error = null)
        chatRepository.searchLinks(term).fold(
            onSuccess = { found -> _channels.value = ListState(found, loading = false) },
            onFailure = { _channels.value = ListState(emptyList(), loading = false) }
        )
        userRepository.searchPeople(term).fold(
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
