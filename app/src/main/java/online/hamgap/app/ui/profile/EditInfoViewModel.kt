package online.hamgap.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Errors
import online.hamgap.app.data.UserProfile

/** Backs the "edit info" page opened from the profile tab. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditInfoViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository
    private val userRepository = ServiceLocator.userRepository

    /** شماره‌ای که با آن وارد شده است؛ تنها شناسه‌ای که اپ از حساب دارد. */
    val phone: String get() = authRepository.displayPhone

    private val _initial = MutableStateFlow<UserProfile?>(null)

    /** The profile as stored when the page opened; the form fields start from it. */
    val initial: StateFlow<UserProfile?> = _initial.asStateFlow()

    /** Live profile, so the username row refreshes after the username page saves. */
    val live: StateFlow<UserProfile?> = authRepository.authState
        .flatMapLatest { uid -> if (uid == null) flowOf(null) else userRepository.observeProfile(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        viewModelScope.launch {
            val uid = authRepository.currentUid ?: return@launch
            _initial.value = userRepository.observeProfile(uid).first { it != null }
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun save(firstName: String, lastName: String, onSaved: () -> Unit) {
        if (_saving.value) return
        viewModelScope.launch {
            _saving.value = true
            _error.value = null
            val result = authRepository.updateAccountInfo(firstName, lastName)
            _saving.value = false
            if (result.isSuccess) {
                authRepository.currentUid?.let {
                    ServiceLocator.chatRepository.updateCachedName(
                        it,
                        listOf(firstName.trim(), lastName.trim()).filter { n -> n.isNotBlank() }.joinToString(" ")
                    )
                }
                onSaved()
            } else {
                _error.value = Errors.firestore(result.exceptionOrNull())
            }
        }
    }
}
