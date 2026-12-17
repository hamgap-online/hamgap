package online.hamgap.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator

/** Where the app is allowed to be before somebody is really let in. */
sealed interface GateState {
    /** Looking at Firebase: nobody has said yet. */
    data object Loading : GateState

    data object SignedOut : GateState

    /** Signed in with a number, but the name and @username are still missing. */
    data object Onboarding : GateState

    /** مسدودشده از اپ مدیریت: فقط صفحه‌ی «حساب مسدود» و خروج، تا وقتی مدیر باز کند. */
    data object Banned : GateState

    data class Ready(val uid: String) : GateState
}

/**
 * One place that decides between the number login form, the first entry form and the app
 * itself. It follows the profile document, so finishing a step moves the app forward without
 * the screens having to tell each other anything.
 */
class AuthGateViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository
    private val userRepository = ServiceLocator.userRepository
    private val chatRepository = ServiceLocator.chatRepository

    /** جلوگیری از اجرای دوباره‌ی عضویت پیش‌فرض هنگام تغییر پروفایل. */
    private var joiningDefaults = false

    private val _state = MutableStateFlow<GateState>(GateState.Loading)
    val state: StateFlow<GateState> = _state.asStateFlow()

    private var profileJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.authState.collect { uid ->
                profileJob?.cancel()
                profileJob = null
                if (uid == null) {
                    _state.value = GateState.SignedOut
                } else {
                    profileJob = viewModelScope.launch { follow(uid) }
                }
            }
        }
    }

    private suspend fun follow(uid: String) {
        // حساب‌های قدیمی که با ایمیل ساخته شده‌اند دیگر راهی به اپ ندارند: تنها راه ورود
        // شماره موبایل است، پس نشستشان بسته می‌شود تا با شماره‌شان وارد شوند.
        if (authRepository.currentPhone.isBlank()) {
            ServiceLocator.signOut()
            _state.value = GateState.SignedOut
            return
        }
        // Repairs what older builds left behind and makes sure the document exists.
        authRepository.ensureProfile()
        userRepository.observeProfile(uid).collect { profile ->
            _state.value = when {
                profile == null -> GateState.Loading
                // مسدودی از همه چیز جلوتر است، حتی از ثبت‌نام ناتمام.
                profile.banned -> GateState.Banned
                profile.needsOnboarding -> GateState.Onboarding
                else -> {
                    // هر حساب تازه یک‌بار عضو گروه و کانال پیش‌فرض می‌شود.
                    if (!profile.defaultsJoined && !joiningDefaults) {
                        joiningDefaults = true
                        viewModelScope.launch {
                            runCatching { chatRepository.joinDefaults() }
                            userRepository.markDefaultsJoined()
                            joiningDefaults = false
                        }
                    }
                    GateState.Ready(uid)
                }
            }
        }
    }
}
