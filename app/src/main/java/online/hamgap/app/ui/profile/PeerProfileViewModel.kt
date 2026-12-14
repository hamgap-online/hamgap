package online.hamgap.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.UserProfile
import online.hamgap.app.util.lastSeenLabel

/**
 * پروفایل کاربر مقابل در گفت‌وگو.
 *
 * همان چیزی که در سند عمومی `users/{uid}` هست خوانده می‌شود: نام، نام کاربری، بیو،
 * عکس، تیک آبی و آخرین بازدید. شماره‌ی موبایل در سند عمومی نیست (فقط هشش برای
 * جست‌وجو)، پس صفحه‌ی پروفایل دیگران شماره نشان نمی‌دهد.
 */
class PeerProfileViewModel(private val peerUid: String) : ViewModel() {

    private val userRepository = ServiceLocator.userRepository

    val peer: StateFlow<UserProfile?> = userRepository.observeProfile(peerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }

    /** «آنلاین» یا «آخرین بازدید …»؛ خالی وقتی پروفایل نرسیده یا مخفی است. */
    val presence: StateFlow<String> = combine(peer, ticker) { profile, _ ->
        if (profile == null) "" else {
            lastSeenLabel(profile.lastSeen, profile.hideLastSeen, profile.isOnline)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val online: StateFlow<Boolean> = combine(peer, ticker) { profile, _ ->
        profile?.isOnline == true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        userRepository.watch(peerUid)
    }

    companion object {
        fun factory(peerUid: String) = viewModelFactory {
            initializer { PeerProfileViewModel(peerUid) }
        }
    }
}
