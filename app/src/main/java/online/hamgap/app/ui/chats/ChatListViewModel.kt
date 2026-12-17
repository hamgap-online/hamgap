package online.hamgap.app.ui.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ChatSummary
import online.hamgap.app.data.ListState
import online.hamgap.app.data.ChatInfo
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job

/**
 * A chat row with the peer's live name, photo and presence already resolved.
 *
 * گروه و کانال پروفایل دونفره ندارند، پس نامشان از خود ردیف می‌آید و آیکن آنلاین
 * نمی‌گیرند؛ [isMany] و [isChannel] برای همین‌اند.
 */
data class ChatRowUi(
    val chat: ChatSummary,
    val name: String,
    val photoUrl: String?,
    val online: Boolean,
    val verified: Boolean = false,
    val isMany: Boolean = false,
    val isChannel: Boolean = false
)

class ChatListViewModel : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository
    private val userRepository = ServiceLocator.userRepository

    val myUid: String? get() = chatRepository.currentUid()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /**
     * سند زنده‌ی هر گروه و کانال: تیک آبی و عکس از همین‌جا می‌آیند، چون مدیر آن‌ها را
     * روی سند اصلی چت می‌نویسد نه روی ردیف فهرست هر عضو. هر چت فقط یک شنونده دارد.
     */
    private val manyInfo = MutableStateFlow<Map<String, ChatInfo>>(emptyMap())
    private val manyWatchers = mutableMapOf<String, Job>()

    private fun watchMany(chatId: String) {
        if (chatId.isBlank() || manyWatchers.containsKey(chatId)) return
        manyWatchers[chatId] = viewModelScope.launch {
            chatRepository.observeChatInfo(chatId).collect { info ->
                if (info != null) {
                    manyInfo.update { it + (chatId to info) }
                    // سازنده: عکس و تیک آبی روی سند لینک هم همگام می‌شود.
                    chatRepository.syncLinkDoc(info)
                }
            }
        }
    }

    private val chats = chatRepository.observeChats()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ListState())

    /** Re-evaluates presence every half minute without touching the network. */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }

    val rows: StateFlow<ListState<ChatRowUi>> = combine(
        chats, userRepository.profiles, _query, ticker, manyInfo
    ) { state, profiles, query, _, many ->
        val needle = query.trim()
        val items = state.items
            .map { chat ->
                val profile = if (chat.isMany) null else profiles[chat.peerUid]
                ChatRowUi(
                    chat = chat,
                    name = when {
                        chat.isMany -> chat.displayName.ifBlank { "گفت‌وگو" }
                        else -> profile?.displayName?.takeIf { it.isNotBlank() }
                            ?: chat.peerName.ifBlank { "گفت‌وگو" }
                    },
                    photoUrl = if (chat.isMany) (many[chat.chatId]?.photoUrl ?: chat.photoUrl) else profile?.photoUrl,
                    online = if (chat.isMany) false else profile?.isOnline == true,
                    verified = if (chat.isMany) many[chat.chatId]?.verified == true else profile?.verified == true,
                    isMany = chat.isMany,
                    isChannel = chat.isChannel
                )
            }
            .filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) }
        ListState(items, state.loading, state.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    init {
        viewModelScope.launch {
            // فقط پروفایل مخاطب‌های دونفره را دنبال می‌کنیم؛ گروه و کانال شناسه‌ی طرف ندارد.
            chats.collect { state ->
                state.items.filterNot { it.isMany }.forEach { userRepository.watch(it.peerUid) }
                state.items.filter { it.isMany }.forEach { watchMany(it.chatId) }
            }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch { chatRepository.deleteChatForMe(chatId) }
    }
}
