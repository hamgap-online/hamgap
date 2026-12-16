package online.hamgap.app.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile

/**
 * انتخاب مخاطب برای افزودن به گروه یا کانال موجود.
 *
 * فهرستش همان مخاطب‌های کاربر است، به‌جز کسانی که همین الان عضو هستند.
 */
class AddMembersViewModel(private val chatId: String) : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    private val chat = chatRepository.observeChatInfo(chatId)

    val isChannel: StateFlow<Boolean> = chat.combine(MutableStateFlow(Unit)) { info, _ -> info?.isChannel == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val people: StateFlow<ListState<UserProfile>> = combine(
        chatRepository.observeChats(), userRepository.profiles, _query, chat
    ) { chats, profiles, term, info ->
        val needle = term.trim()
        val already = info?.memberIds.orEmpty().toSet()
        val items = chats.items
            .filterNot { it.isMany }
            .mapNotNull { row ->
                if (row.peerUid.isBlank() || row.peerUid in already) return@mapNotNull null
                profiles[row.peerUid]
                    ?: UserProfile(uid = row.peerUid, displayName = row.peerName.ifBlank { "کاربر" })
            }
            .distinctBy { it.uid }
            .filter { needle.isEmpty() || it.displayName.contains(needle, ignoreCase = true) }
            .sortedBy { it.displayName.lowercase() }
        ListState(items, loading = chats.loading, error = chats.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    init {
        viewModelScope.launch {
            chatRepository.observeChats().collect { state ->
                state.items.filterNot { it.isMany }.forEach { userRepository.watch(it.peerUid) }
            }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun toggle(uid: String) {
        val now = _selected.value
        _selected.value = if (uid in now) now - uid else now + uid
    }

    fun add() {
        if (_saving.value || _selected.value.isEmpty()) return
        val chosen = people.value.items.filter { it.uid in _selected.value }
        viewModelScope.launch {
            _saving.value = true
            chatRepository.addMembers(chatId, chosen).fold(
                onSuccess = { _done.value = true },
                onFailure = { _error.value = it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it) }
            )
            _saving.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
        fun factory(chatId: String) = viewModelFactory { initializer { AddMembersViewModel(chatId) } }
    }
}
