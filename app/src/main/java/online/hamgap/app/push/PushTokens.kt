package online.hamgap.app.push

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging

/**
 * توکن همین گوشی زیر پروفایل کاربر ذخیره می‌شود: `users/{uid}/devices/{token}`.
 *
 * یک کاربر می‌تواند چند گوشی داشته باشد، پس هر گوشی سند خودش را دارد و اسکریپت اعلان
 * به همه‌شان پوش می‌فرستد. توکن در قوانین Firestore فقط برای صاحبش قابل خواندن و
 * نوشتن است و اسکریپت با دسترسی سرور می‌خواندش.
 */
object PushTokens {

    private const val PREFS = "hamgap_prefs"
    private const val KEY_TOKEN = "fcm_token"

    private val firestore: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    /** توکن تازه‌ی FCM را نگه می‌دارد و اگر کاربر وارد شده باشد روی پروفایلش می‌نشاند. */
    fun remember(context: Context, token: String) {
        if (token.isBlank()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, token).apply()
        save(token)
    }

    /** توکن فعلی را می‌گیرد و ثبت می‌کند؛ بعد از ورود به حساب صدا زده می‌شود. */
    fun sync(context: Context) {
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token -> remember(context, token) }
    }

    private fun save(token: String) {
        val uid = auth.currentUser?.uid ?: return
        firestore.collection("users").document(uid).collection("devices").document(token)
            .set(
                mapOf(
                    "token" to token,
                    "platform" to "android",
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
    }

    /** با خروج از حساب، این گوشی دیگر اعلان نگیرد. */
    fun removeDevice() {
        val uid = auth.currentUser?.uid ?: return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (token.isBlank()) return@addOnSuccessListener
            firestore.collection("users").document(uid).collection("devices").document(token)
                .delete()
        }
    }
}
