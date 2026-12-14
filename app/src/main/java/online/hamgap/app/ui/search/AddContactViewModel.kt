package online.hamgap.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.OtpApi
import online.hamgap.app.data.UserProfile

/**
 * Backs the "new contact" sheet.
 *
 * مثل تلگرام: نام و شماره گرفته می‌شود، شماره در هم‌گپ پیدا می‌شود و گفت‌وگو باز می‌شود.
 * نامی که کاربر می‌نویسد روی خلاصه‌ی گفت‌وگوی خودش ذخیره می‌شود، پس همان اسمی است که بعداً
 * در فهرست مخاطبین و گفت‌وگوها می‌بیند.
 */
class AddContactViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository
    private val authRepository = ServiceLocator.authRepository

    sealed interface State {
        data object Idle : State
        data object Working : State
        data class Failed(val text: String) : State
        /** Chat is ready: open it. */
        data class Done(val chatId: String, val peerUid: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** پروفایل خودم، برای نمایش کد QR داخل همین فرم. */
    val myCard: StateFlow<UserProfile?> = userRepository.profiles
        .map { all -> authRepository.currentUid?.let { all[it] } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** نام کامل مخاطب از نام و نام خانوادگی. */
    fun fullName(name: String, lastName: String): String =
        listOf(name.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    fun submit(name: String, lastName: String, countryCode: String, number: String) {
        if (_state.value is State.Working) return
        val display = fullName(name, lastName)
        if (display.isBlank()) {
            _state.value = State.Failed("نام مخاطب را بنویس")
            return
        }
        val phone = OtpApi.normalizePhone(countryCode + number)
        if (!OtpApi.looksLikePhone(phone)) {
            _state.value = State.Failed("شماره را با کد کشور و فقط با رقم بنویس")
            return
        }
        if (phone == authRepository.currentPhone) {
            _state.value = State.Failed("این شماره خودِ توست")
            return
        }
        _state.value = State.Working
        viewModelScope.launch {
            userRepository.findByPhone(phone).fold(
                onSuccess = { peer -> if (peer == null) notFound() else open(peer, display) },
                onFailure = { _state.value = State.Failed(Errors.firestore(it)) }
            )
        }
    }

    private fun notFound() {
        _state.value = State.Failed("کاربری با این شماره در هم‌گپ پیدا نشد. می‌توانی او را دعوت کنی.")
    }

    private suspend fun open(peer: UserProfile, savedName: String) {
        chatRepository.openDirectChat(peer).fold(
            onSuccess = { chatId ->
                // اسمی که کاربر انتخاب کرده، مثل مخاطب ذخیره‌شده در تلگرام، روی ردیف خودش می‌ماند.
                chatRepository.renamePeer(chatId, savedName)
                _state.value = State.Done(chatId, peer.uid)
            },
            onFailure = {
                _state.value = State.Failed(
                    it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it)
                )
            }
        )
    }

    fun reset() {
        _state.value = State.Idle
    }
}
