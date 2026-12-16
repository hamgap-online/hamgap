package online.hamgap.app.ui.search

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
import online.hamgap.app.data.ChatKind
import online.hamgap.app.data.ChatLinks
import online.hamgap.app.data.Errors
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile

/**
 * ساختن گروه یا کانال تازه.
 *
 * قدم اول انتخاب اعضا از میان مخاطب‌های خود کاربر است و قدم دوم نام و توضیح.
 * گروه بدون عضو ساخته نمی‌شود ولی کانال می‌تواند بی‌مشترک شروع شود؛ همان کاری که
 * در تلگرام هم می‌شود.
 */
class CreateChatViewModel(private val kind: String) : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    val isChannel: Boolean = kind == ChatKind.CHANNEL

    /** نام روی نوار بالا و دکمه‌ی آخر. */
    val titleOfScreen: String get() = if (isChannel) "کانال جدید" else "گروه جدید"

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected.asStateFlow()

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    private val _about = MutableStateFlow("")
    val about: StateFlow<String> = _about.asStateFlow()

    /** لینک عمومی کانال؛ اجباری است و همان قاعده‌ی تلگرام را دارد. */
    private val _link = MutableStateFlow("")
    val link: StateFlow<String> = _link.asStateFlow()

    private val _creating = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = _creating.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _created = MutableStateFlow<String?>(null)
    val created: StateFlow<String?> = _created.asStateFlow()

    /** مخاطب‌های کاربر برای انتخاب شدن. */
    val people: StateFlow<ListState<UserProfile>> = combine(
        chatRepository.observeChats(), userRepository.profiles, _query
    ) { chats, profiles, term ->
        val needle = term.trim()
        val items = chats.items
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

    fun onNameChange(value: String) {
        _name.value = value.take(120)
    }

    fun onAboutChange(value: String) {
        _about.value = value.take(500)
    }

    fun onLinkChange(value: String) {
        _link.value = ChatLinks.normalize(value).take(ChatLinks.MAX)
    }

    /** لینک معتبر است؟ برای کانال اجباری است، برای گروه اختیاری. */
    val linkProblem: String?
        get() = when {
            _link.value.isBlank() -> if (isChannel) "یک لینک عمومی برای کانال انتخاب کن" else null
            !ChatLinks.isValid(_link.value) -> "لینک باید ۵ تا ۳۲ نویسه باشد: حروف کوچک انگلیسی، رقم و زیرخط"
            else -> null
        }

    /** «بعدی» فقط وقتی معنی دارد که برای گروه دست‌کم یک نفر انتخاب شده باشد. */
    fun canContinue(): Boolean = isChannel || _selected.value.isNotEmpty()

    fun create() {
        if (_creating.value) return
        linkProblem?.let {
            _error.value = it
            return
        }
        val chosen = people.value.items.filter { it.uid in _selected.value }
        viewModelScope.launch {
            _creating.value = true
            chatRepository.createChat(kind, _name.value, _about.value, chosen, _link.value).fold(
                onSuccess = { chatId -> _created.value = chatId },
                onFailure = {
                    _error.value = it.message?.takeIf { m -> m.isNotBlank() }
                        ?: Errors.firestore(it)
                }
            )
            _creating.value = false
        }
    }

    fun consumeCreated() {
        _created.value = null
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
        fun factory(kind: String) = viewModelFactory {
            initializer { CreateChatViewModel(kind) }
        }
    }
}
