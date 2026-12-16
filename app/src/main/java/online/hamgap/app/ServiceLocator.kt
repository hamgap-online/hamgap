package online.hamgap.app

import android.content.Context
import online.hamgap.app.data.AuthRepository
import online.hamgap.app.data.CallRepository
import online.hamgap.app.data.ChatRepository
import online.hamgap.app.data.DiscoverRepository
import online.hamgap.app.data.Outbox
import online.hamgap.app.data.UserRepository

/** Single place that creates the Firebase backed repositories. */
object ServiceLocator {

    /**
     * Context برنامه، برای جاهایی که به فایل‌های داخلی اپ نیاز دارند؛ مهم‌ترینش صف
     * ارسال ([Outbox]) است که پیوست‌های نرفته را روی حافظه نگه می‌دارد.
     */
    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val authRepository: AuthRepository by lazy { AuthRepository() }
    val userRepository: UserRepository by lazy { UserRepository() }
    val chatRepository: ChatRepository by lazy { ChatRepository() }
    val discoverRepository: DiscoverRepository by lazy { DiscoverRepository() }
    val callRepository: CallRepository by lazy { CallRepository() }

    /** Signs out and drops every in-memory trace of the account. */
    fun signOut() {
        // پیوست‌های نرفته‌ی حساب قبلی نباید برای حساب بعدی روی گوشی بمانند.
        if (this::appContext.isInitialized) Outbox.clear(appContext)
        userRepository.clearCache()
        chatRepository.reset()
        authRepository.signOut()
    }
}
