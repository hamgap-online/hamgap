package online.hamgap.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.UserProfile

class ProfileViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val authRepository = ServiceLocator.authRepository
    private val uid: String? = authRepository.currentUid

    val profile: StateFlow<UserProfile?> =
        (uid?.let { userRepository.observeProfile(it) } ?: flowOf<UserProfile?>(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun saveName(raw: String, onSaved: () -> Unit) {
        val name = raw.trim()
        if (name.isBlank()) {
            _error.value = ERROR_EMPTY
            return
        }
        viewModelScope.launch {
            _saving.value = true
            _error.value = null
            val result = authRepository.updateDisplayName(name)
            _saving.value = false
            if (result.isSuccess) {
                onSaved()
            } else {
                _error.value = result.exceptionOrNull()?.message ?: ERROR_GENERIC
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun signOut() = authRepository.signOut()

    private companion object {
        const val ERROR_EMPTY = "نام نمایشی نمی‌تواند خالی باشد"
        const val ERROR_GENERIC = "ذخیره نشد، دوباره تلاش کن"
    }
}
