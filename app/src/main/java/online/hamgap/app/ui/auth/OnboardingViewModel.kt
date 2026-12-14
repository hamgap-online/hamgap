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

/**
 * The first entry form: a name, an optional family name and a @username are required before
 * the chats open. Nothing here can be skipped, and the handle is checked against the server.
 */
class OnboardingViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository

    /** شماره‌ای که با آن وارد شده است؛ تنها شناسه‌ای که اپ از حساب دارد. */
    val phone: String get() = authRepository.displayPhone

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _status = MutableStateFlow<Status>(Status.None)
    val status: StateFlow<Status> = _status.asStateFlow()

    private var checkJob: Job? = null

    sealed interface Status {
        data object None : Status
        data object Checking : Status
        data object Free : Status
        data class Problem(val text: String) : Status
    }

    /** Typed handles are lowered and stripped of the "@" before anything is asked of the server. */
    fun clean(raw: String): String = raw.trim().removePrefix("@").lowercase()

    fun looksLikeUsername(raw: String): Boolean = authRepository.isValidUsername(clean(raw))

    /** Called on every keystroke: validates locally, then asks the server after a short pause. */
    fun onUsernameTyped(raw: String) {
        checkJob?.cancel()
        val value = clean(raw)
        if (value.isEmpty()) {
            _status.value = Status.None
            return
        }
        if (!authRepository.isValidUsername(value)) {
            _status.value = if (value.length < 5) Status.None
            else Status.Problem("فقط a–z، ۰–۹ و _ مجاز است")
            return
        }
        _status.value = Status.Checking
        checkJob = viewModelScope.launch {
            delay(450)
            authRepository.isUsernameFree(value).fold(
                onSuccess = { free ->
                    _status.value = if (free) Status.Free
                    else Status.Problem("این نام کاربری قبلاً گرفته شده")
                },
                onFailure = { _status.value = Status.Problem(Errors.firestore(it)) }
            )
        }
    }

    fun submit(firstName: String, lastName: String, username: String) {
        if (_saving.value) return
        _error.value = null
        val handle = clean(username)
        if (firstName.isBlank()) {
            _error.value = "نام نمی‌تواند خالی باشد"
            return
        }
        if (!authRepository.isValidUsername(handle)) {
            _error.value = "نام کاربری باید ۵ تا ۲۴ نویسه و فقط a-z، ۰-۹ و _ باشد"
            return
        }
        viewModelScope.launch {
            _saving.value = true
            val result = authRepository.completeOnboarding(firstName, lastName, handle)
            _saving.value = false
            if (result.isFailure) {
                _error.value = Errors.firestore(result.exceptionOrNull())
            }
        }
    }
}
