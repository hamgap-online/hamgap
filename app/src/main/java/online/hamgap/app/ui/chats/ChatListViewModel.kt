package online.hamgap.app.ui.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ChatSummary
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile

class ChatListViewModel : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository
    private val authRepository = ServiceLocator.authRepository
    private val userRepository = ServiceLocator.userRepository

    val myUid: String? = chatRepository.currentUid()

    val chats: StateFlow<ListState<ChatSummary>> = chatRepository.observeChats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    val myName: StateFlow<String> = (myUid?.let { userRepository.observeProfile(it) } ?: flowOf<UserProfile?>(null))
        .map { it?.displayName.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    fun signOut() = authRepository.signOut()
}
