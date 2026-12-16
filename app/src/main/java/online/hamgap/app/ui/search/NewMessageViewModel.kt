package online.hamgap.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
 * صفحه‌ی «پیام جدید» که از دکمه‌ی بالای تب گفت‌وگوها باز می‌شود.
 *
 * بالای صفحه دو راه گروه و کانال است و پایینش همان مخاطب‌هایی که کاربر با آن‌ها
 * گفت‌وگو دارد؛ با یک ضربه روی هر کدام، گفت‌وگوی دونفره باز می‌شود. جست‌وجو فقط
 * همین فهرست را صافی می‌کند و به شبکه نمی‌رود، چون مخاطب تازه از تب مخاطبین
 * اضافه می‌شود.
 */
class NewMessageViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** مخاطب‌های دونفره‌ی کاربر، با نام و عکس تازه‌ی پروفایلشان. */
    val people: StateFlow<ListState<UserProfile>> = combine(
        chatRepository.observeChats(), userRepository.profiles, _query
    ) { chats, profiles, term ->
        val needle = term.trim()
        val items = chats.items
            // گروه و کانال مخاطب نیستند؛ برای ساختنشان دو گزینه‌ی بالای صفحه است.
            .filterNot { it.isMany }
            .mapNotNull { chat ->
                if (chat.peerUid.isBlank()) return@mapNotNull null
                profiles[chat.peerUid]
                    ?: UserProfile(uid = chat.peerUid, displayName = chat.peerName.ifBlank { "کاربر" })
            }
            .distinctBy { it.uid }
            .filter { needle.isEmpty() || it.displayName.contains(needle, ignoreCase = true) }
            .sortedBy { it.displayName.lowercase() }
        ListState(items, loading = chats.loading, error = chats.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _opening = MutableStateFlow(false)
    val opening: StateFlow<Boolean> = _opening.asStateFlow()

    private val _openedChat = MutableStateFlow<Pair<String, String>?>(null)
    val openedChat: StateFlow<Pair<String, String>?> = _openedChat.asStateFlow()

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
