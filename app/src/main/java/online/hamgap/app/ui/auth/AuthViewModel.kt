package online.hamgap.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors

class AuthViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun submit(signUp: Boolean, email: String, password: String, displayName: String) {
        if (_busy.value) return
        if (email.isBlank() || password.isBlank()) {
            _error.value = "ایمیل و رمز را کامل بنویس"
            return
        }
        if (signUp && displayName.isBlank()) {
            _error.value = "یک نام نمایشی بنویس"
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            val result = if (signUp) {
                authRepository.signUp(email, password, displayName)
            } else {
                authRepository.signIn(email, password)
            }
            result.exceptionOrNull()?.let { _error.value = Errors.auth(it) }
            _busy.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }
}
