package online.hamgap.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.SharingStarted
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
