package online.hamgap.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.OtpApi
import online.hamgap.app.data.UserProfile

/** Backs the "new contact" sheet: find one person by their exact number and open a chat. */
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

    /** Joins the country code and the number, then looks for that exact number. */
    fun submit(countryCode: String, number: String) {
        if (_state.value is State.Working) return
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
                onSuccess = { peer -> if (peer == null) notFound() else open(peer) },
                onFailure = { _state.value = State.Failed(Errors.firestore(it)) }
            )
        }
    }

    private fun notFound() {
        _state.value = State.Failed("کاربری با این شماره در هم‌گپ پیدا نشد. می‌توانی او را دعوت کنی.")
    }

    private suspend fun open(peer: UserProfile) {
        chatRepository.openDirectChat(peer).fold(
            onSuccess = { chatId -> _state.value = State.Done(chatId, peer.uid) },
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
