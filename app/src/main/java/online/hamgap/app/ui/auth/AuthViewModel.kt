package online.hamgap.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors

class AuthViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _info = MutableStateFlow<String?>(null)
    val info: StateFlow<String?> = _info.asStateFlow()

    fun submit(signUp: Boolean, email: String, password: String, displayName: String) {
        if (_busy.value) return
        _info.value = null
        val address = email.trim()
        when {
            address.isBlank() || password.isBlank() -> {
                _error.value = "ایمیل و رمز را کامل بنویس"
                return
            }
            !android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches() -> {
                _error.value = "ایمیل درست نیست"
                return
            }
            signUp && displayName.isBlank() -> {
                _error.value = "یک نام نمایشی بنویس"
                return
            }
            signUp && password.length < 6 -> {
                _error.value = "رمز باید حداقل ۶ کاراکتر باشد"
                return
            }
        }
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            val result = if (signUp) {
                authRepository.signUp(address, password, displayName)
            } else {
                authRepository.signIn(address, password)
            }
            result.exceptionOrNull()?.let { _error.value = Errors.auth(it) }
            _busy.value = false
        }
    }

    fun resetPassword(email: String) {
        if (_busy.value) return
        _info.value = null
        if (email.isBlank()) {
            _error.value = "اول ایمیلت را بنویس، بعد «فراموشی رمز» را بزن"
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            authRepository.sendPasswordReset(email).fold(
                onSuccess = { _info.value = "لینک بازنشانی رمز به ایمیلت فرستاده شد" },
                onFailure = { _error.value = Errors.auth(it) }
            )
            _busy.value = false
        }
    }

    fun clearMessages() {
        _error.value = null
        _info.value = null
    }
}
