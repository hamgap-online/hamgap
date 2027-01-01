package online.hamgap.app.ui.profile

import online.hamgap.app.data.Errors
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.GroupInfo
import online.hamgap.app.data.UserProfile

/**
 * اطلاعات گروه برای صفحه‌ی «اطلاعات گروه»: نام، اعضا و سازنده از سند گروه، و پروفایل
 * هر عضو از مخزن کاربران (همان که چت گروهی برای نام بالای پیام‌ها می‌خواند).
 */
class GroupProfileViewModel(private val chatId: String) : ViewModel() {

    private val chatRepository = ServiceLocator.chatRepository
    private val userRepository = ServiceLocator.userRepository

    val group: StateFlow<GroupInfo?> = chatRepository.observeGroup(chatId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val profiles: StateFlow<Map<String, UserProfile>> = userRepository.profiles

    val myUid: String? get() = chatRepository.currentUid()

    private val _leaving = MutableStateFlow(false)
    val leaving: StateFlow<Boolean> = _leaving.asStateFlow()

    private val _left = MutableStateFlow(false)
    /** از گروه بیرون آمدی؛ صفحه باید تا فهرست گفت‌وگوها برگردد. */
    val left: StateFlow<Boolean> = _left.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    /** ترک گروه: از اعضا کم می‌شوی و ردیفش از فهرست خودت پاک می‌شود. */
    fun leave() {
        if (_leaving.value) return
        _leaving.value = true
        viewModelScope.launch {
            chatRepository.leaveGroup(chatId).fold(
                onSuccess = { _left.value = true },
                onFailure = {
                    _leaving.value = false
                    _message.value = Errors.friendly(it, "ترک گروه نشد، دوباره تلاش کن")
                }
            )
        }
    }

    init {
        viewModelScope.launch {
            group.collect { info -> info?.members?.forEach(userRepository::watch) }
        }
    }

    companion object {
        fun factory(chatId: String) = viewModelFactory {
            initializer { GroupProfileViewModel(chatId) }
        }
    }
}
