package online.hamgap.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors

/** Backs the "confirm your address" page shown between sign up and the first entry form. */
class VerifyEmailViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository

    val email: String get() = authRepository.currentEmail

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _info = MutableStateFlow<String?>(null)
    val info: StateFlow<String?> = _info.asStateFlow()

    /** Seconds left before the link may be sent again, so the mail server is not hammered. */
    private val _cooldown = MutableStateFlow(0)
    val cooldown: StateFlow<Int> = _cooldown.asStateFlow()

    private var cooldownJob: Job? = null

    init {
        // The link is normally opened on the same phone, so the account is asked again every
        // few seconds: the moment it is confirmed, the gate moves on by itself.
        viewModelScope.launch {
            while (true) {
                delay(POLL_MS)
                if (authRepository.currentUid == null) break
                val verified = authRepository.refreshVerification().getOrDefault(false)
                if (verified) break
            }
        }
    }

    fun checkNow() {
        if (_checking.value) return
        _info.value = null
        viewModelScope.launch {
            _checking.value = true
            authRepository.refreshVerification().fold(
                onSuccess = { verified ->
                    if (!verified) {
                        _error.value = "هنوز تأیید نشده. لینک را باز کن و دوباره امتحان کن."
                    }
                },
                onFailure = { _error.value = Errors.auth(it) }
            )
            _checking.value = false
        }
    }

    fun resend() {
        if (_cooldown.value > 0) return
        _error.value = null
        _info.value = null
        viewModelScope.launch {
            authRepository.sendVerificationEmail().fold(
                onSuccess = {
                    _info.value = "لینک تازه فرستاده شد"
                    startCooldown()
                },
                onFailure = { _error.value = Errors.auth(it) }
            )
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            _cooldown.value = COOLDOWN_SECONDS
            while (_cooldown.value > 0) {
                delay(1_000)
                _cooldown.value -= 1
            }
        }
    }

    fun signOut() = authRepository.signOut()

    fun clearMessages() {
        _error.value = null
        _info.value = null
    }

    private companion object {
        const val POLL_MS = 4_000L
        const val COOLDOWN_SECONDS = 30
    }
}
