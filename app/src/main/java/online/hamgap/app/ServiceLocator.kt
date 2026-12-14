package online.hamgap.app

import online.hamgap.app.data.AuthRepository
import online.hamgap.app.data.ChatRepository
import online.hamgap.app.data.DiscoverRepository
import online.hamgap.app.data.UserRepository
import online.hamgap.app.push.PushTokens

/** Single place that creates the Firebase backed repositories. */
object ServiceLocator {
    val authRepository: AuthRepository by lazy { AuthRepository() }
    val userRepository: UserRepository by lazy { UserRepository() }
    val chatRepository: ChatRepository by lazy { ChatRepository() }
    val discoverRepository: DiscoverRepository by lazy { DiscoverRepository() }

    /** Signs out and drops every in-memory trace of the account. */
    fun signOut() {
        // این گوشی نباید برای حساب قبلی اعلان بگیرد.
        PushTokens.removeDevice()
        userRepository.clearCache()
        chatRepository.reset()
        authRepository.signOut()
    }
}
