package online.hamgap.app

import online.hamgap.app.data.AuthRepository
import online.hamgap.app.data.ChatRepository
import online.hamgap.app.data.UserRepository

/** Single place that creates the Firebase backed repositories. */
object ServiceLocator {
    val authRepository: AuthRepository by lazy { AuthRepository() }
    val userRepository: UserRepository by lazy { UserRepository() }
    val chatRepository: ChatRepository by lazy { ChatRepository() }
}
