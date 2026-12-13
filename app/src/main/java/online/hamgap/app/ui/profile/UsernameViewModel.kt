package online.hamgap.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors

/** Backs the dedicated "username" page opened from the edit info page. */
class UsernameViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository
    private val userRepository = ServiceLocator.userRepository

    /** The username stored when the page opened; null until the profile has loaded. */
    private val _current = MutableStateFlow<String?>(null)
    val current: StateFlow<String?> = _current.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** Message under the field: error, "free" confirmation or the checking state. */
    private val _status = MutableStateFlow<Status>(Status.None)
    val status: StateFlow<Status> = _status.asStateFlow()

    private var checkJob: Job? = null

    sealed interface Status {
        data object None : Status
        data object Checking : Status
        data object Free : Status
        data class Problem(val text: String) : Status
    }

    init {
        viewModelScope.launch {
            val uid = authRepository.currentUid ?: return@launch
            _current.value = userRepository.observeProfile(uid).first { it != null }?.username.orEmpty()
        }
    }

    /** Called on every keystroke: validates locally, then asks the server after a short pause. */
    fun onTyped(raw: String) {
        checkJob?.cancel()
        val value = raw.trim().lowercase()
        if (value.isEmpty() || value == _current.value) {
            _status.value = Status.None
            return
        }
        if (!authRepository.isValidUsername(value)) {
            _status.value = if (value.length < 5) Status.None
            else Status.Problem("فقط a-z، ۰-۹ و _ مجاز است")
            return
        }
        _status.value = Status.Checking
        checkJob = viewModelScope.launch {
            delay(450)
            authRepository.isUsernameFree(value).fold(
                onSuccess = { free ->
                    _status.value = if (free) Status.Free else Status.Problem("این نام کاربری قبلاً گرفته شده")
                },
                onFailure = { _status.value = Status.Problem(Errors.firestore(it)) }
            )
        }
    }

    fun save(raw: String, onSaved: () -> Unit) {
        if (_saving.value) return
        viewModelScope.launch {
            _saving.value = true
            val result = authRepository.updateUsername(raw)
            _saving.value = false
            if (result.isSuccess) onSaved()
            else _status.value = Status.Problem(Errors.firestore(result.exceptionOrNull()))
        }
    }
}
