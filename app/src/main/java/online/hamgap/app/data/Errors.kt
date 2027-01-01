package online.hamgap.app.data

import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.IOException

/**
 * تنها جای ساختن پیام خطا برای کاربر. هیچ متن فنی به صفحه نمی‌رسد؛ جزئیات فقط در Logcat می‌ماند.
 */
object Errors {

    const val GENERIC = "متأسفانه مشکلی پیش آمد. لطفاً دوباره تلاش کنید."
    const val OFFLINE = "اتصال اینترنت خود را بررسی کنید."
    const val LOGIN = "ورود انجام نشد. لطفاً دوباره تلاش کنید."
    const val SERVER = "سرویس موقتاً در دسترس نیست. کمی بعد تلاش کنید."
    const val UNKNOWN = "درخواست شما انجام نشد. لطفاً دوباره تلاش کنید."

    private const val MAX_LENGTH = 80
    private val latin = Regex("[A-Za-z_{}<>]")
    private val persian = Regex("[\\u0600-\\u06FF]")

    /** فقط متن کوتاهِ فارسی و بدون جزئیات فنی را نگه می‌دارد؛ وگرنه [fallback]. */
    fun clean(message: String?, fallback: String = UNKNOWN): String {
        val text = message?.trim().orEmpty()
        val safe = text.length in 1..MAX_LENGTH && '\n' !in text &&
            persian.containsMatchIn(text) && !latin.containsMatchIn(text) && "فایربیس" !in text
        return if (safe) text else fallback
    }

    fun friendly(error: Throwable?, fallback: String = UNKNOWN): String {
        if (error == null) return fallback
        Log.w("Hamgap", "error shown to user", error)
        return when (error) {
            is FirebaseNetworkException, is IOException -> OFFLINE
            is FirebaseFirestoreException -> when (error.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> OFFLINE
                FirebaseFirestoreException.Code.INTERNAL,
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> SERVER
                else -> fallback
            }
            is FirebaseAuthException ->
                if (error.errorCode == "ERROR_NETWORK_REQUEST_FAILED") OFFLINE else LOGIN
            else -> clean(error.message, fallback)
        }
    }

    fun firestore(error: Throwable?): String = friendly(error, UNKNOWN)

    fun auth(error: Throwable?): String = friendly(error, LOGIN)
}
