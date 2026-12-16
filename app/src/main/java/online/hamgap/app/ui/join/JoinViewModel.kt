package online.hamgap.app.ui.join

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ChatKind
import online.hamgap.app.data.ChatLinks
import online.hamgap.app.data.Errors
import online.hamgap.app.data.LinkTarget

/**
 * صفحه‌ی لینک گروه و کانال.
 *
 * اول مقصد لینک خوانده می‌شود؛ اگر کاربر از قبل عضو باشد مستقیم به گفت‌وگو
 * می‌رود و اگر نباشد پیش‌نمایش (نام، نوع، تعداد اعضا) با دکمه‌ی عضویت می‌آید.
 */
class JoinViewModel(private val rawLink: String) : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository

    val link: String = ChatLinks.normalize(rawLink)

    private val _target = MutableStateFlow<LinkTarget?>(null)
    val target: StateFlow<LinkTarget?> = _target.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _joining = MutableStateFlow(false)
    val joining: StateFlow<Boolean> = _joining.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** پس از عضویت (یا اگر از قبل عضو بود) شناسه‌ی گفت‌وگو برای باز کردن. */
    private val _openChat = MutableStateFlow<String?>(null)
    val openChat: StateFlow<String?> = _openChat.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            val found = chatRepository.resolveLink(link)
            _target.value = found
            if (found == null) _error.value = "این لینک پیدا نشد یا حذف شده است"
            else if (found.joined) _openChat.value = found.chatId
            _loading.value = false
        }
    }

    fun join() {
        if (_joining.value) return
        viewModelScope.launch {
            _joining.value = true
            chatRepository.joinByLink(link).fold(
                onSuccess = { chatId -> _openChat.value = chatId },
                onFailure = {
                    _error.value = it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it)
                }
            )
            _joining.value = false
        }
    }

    fun isChannel(): Boolean = _target.value?.type == ChatKind.CHANNEL

    companion object {
        fun factory(link: String) = viewModelFactory {
            initializer { JoinViewModel(link) }
        }
    }
}
