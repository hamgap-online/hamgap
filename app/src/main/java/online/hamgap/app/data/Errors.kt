package online.hamgap.app.data

import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException

/** Turns Firebase failures into something a Persian speaking user can act on. */
object Errors {

    fun firestore(error: Throwable?): String {
        val code = (error as? FirebaseFirestoreException)?.code
        return when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "دسترسی به پایگاه داده رد شد. قوانین Firestore را به‌روزرسانی کن."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "اتصال به سرور برقرار نشد. اینترنت را بررسی کن."
            FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                "این درخواست به تنظیمات اضافه در Firestore نیاز دارد."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "این گفت‌وگو پیدا نشد."
            else -> error?.localizedMessage ?: "خطای ناشناخته"
        }
    }

    fun auth(error: Throwable?): String {
        val code = (error as? FirebaseAuthException)?.errorCode
            ?: return error?.localizedMessage ?: "خطای ناشناخته"
        return when (code) {
            // پیام‌ها عمداً از ایمیل و رمز حرف نمی‌زنند: کاربر فقط شماره می‌بیند و پشت
            // صحنه شماره به یک نشانی خصوصی تبدیل می‌شود.
            "ERROR_INVALID_EMAIL", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                "ورود با این شماره ممکن نشد، دوباره تلاش کن"
            "ERROR_EMAIL_ALREADY_IN_USE" -> "این شماره قبلاً با رمز دیگری ثبت شده است"
            "ERROR_WEAK_PASSWORD" -> "ورود با این شماره ممکن نشد، دوباره تلاش کن"
            "ERROR_USER_NOT_FOUND" -> "حسابی با این شماره پیدا نشد"
            "ERROR_NETWORK_REQUEST_FAILED" -> "اتصال اینترنت برقرار نیست"
            "ERROR_TOO_MANY_REQUESTS" -> "تلاش زیاد بود، کمی بعد دوباره امتحان کن"
            "ERROR_OPERATION_NOT_ALLOWED" -> "ورود با شماره در فایربیس فعال نیست"
            else -> error?.localizedMessage ?: "خطای ناشناخته"
        }
    }
}
