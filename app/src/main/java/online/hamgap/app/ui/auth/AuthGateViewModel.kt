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

    /** Signed in, but the confirmation link in the mailbox has not been clicked. */
    data object VerifyEmail : GateState

    /** Confirmed address, but the name or the @username is still missing. */
    data object Onboarding : GateState

    data class Ready(val uid: String) : GateState
}

/**
 * One place that decides between the login form, the "check your mail" page, the first entry
 * form and the app itself. It follows the profile document, so finishing a step moves the app
 * forward without the screens having to tell each other anything.
 */
class AuthGateViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository
    private val userRepository = ServiceLocator.userRepository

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
        // Repairs what older builds left behind and makes sure the document exists.
        authRepository.ensureProfile()
        userRepository.observeProfile(uid).collect { profile ->
            _state.value = when {
                profile == null -> GateState.Loading
                profile.pendingVerification && !authRepository.isEmailVerified ->
                    GateState.VerifyEmail
                profile.needsOnboarding -> GateState.Onboarding
                else -> GateState.Ready(uid)
            }
        }
    }
}
