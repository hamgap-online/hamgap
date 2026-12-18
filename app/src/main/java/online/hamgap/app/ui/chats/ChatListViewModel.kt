package online.hamgap.app.ui.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ChatSummary
import online.hamgap.app.data.ListState
import online.hamgap.app.util.NetworkStatus

/** A chat row with the peer's live name, photo and presence already resolved. */
data class ChatRowUi(
    val chat: ChatSummary,
    val name: String,
    val photoUrl: String?,
    val online: Boolean,
    val verified: Boolean = false
)

class ChatListViewModel : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository
    private val userRepository = ServiceLocator.userRepository

    val myUid: String? get() = chatRepository.currentUid()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val chats = chatRepository.observeChats()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ListState())

    /** Re-evaluates presence every half minute without touching the network. */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }

    /**
     * تیک آبی گروه‌ها. ردیف فهرست هر عضو این فیلد را ندارد (پنل مدیریت فقط سند اصلی
     * گروه را عوض می‌کند)، پس سند گروه را زنده می‌خوانیم.
     */
    private val groupVerified = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val groupWatchers = HashMap<String, Job>()

    private fun watchGroup(chatId: String) {
        if (groupWatchers.containsKey(chatId)) return
        groupWatchers[chatId] = viewModelScope.launch {
            chatRepository.observeGroup(chatId).collect { info ->
                if (info != null) groupVerified.update { it + (chatId to info.verified) }
            }
        }
    }

    val rows: StateFlow<ListState<ChatRowUi>> = combine(
        chats, userRepository.profiles, _query, ticker, groupVerified
    ) { state, profiles, query, _, groupTicks ->
        val needle = query.trim()
        val items = state.items
            .map { chat ->
                val profile = profiles[chat.peerUid]
                ChatRowUi(
                    chat = chat,
                    name = (if (chat.isGroup) null else profile?.displayName?.takeIf { it.isNotBlank() })
                        ?: chat.peerName.ifBlank { "گفت‌وگو" },
                    photoUrl = if (chat.isGroup) chat.photoUrl else profile?.photoUrl,
                    online = profile?.isOnline == true,
                    verified = if (chat.isGroup) (groupTicks[chat.chatId] ?: chat.verified)
                    else profile?.verified == true
                )
            }
            .filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) }
        ListState(items, state.loading, state.error, state.fromCache)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    /** اینترنت گوشی وصل است یا نه؛ برای نوشته‌ی بالای صفحه («در حال اتصال...»). */
    val connected: StateFlow<Boolean> = NetworkStatus.observe(ServiceLocator.appContext)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            NetworkStatus.isConnected(ServiceLocator.appContext)
        )

    init {
        viewModelScope.launch {
            chats.collect { state -> state.items.forEach {
                    if (it.isGroup) watchGroup(it.chatId) else userRepository.watch(it.peerUid)
                } }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch { chatRepository.deleteChatForMe(chatId) }
    }
}
