package online.hamgap.app.push

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * بعد از هر پیام، اسکریپت اعلان را خبر می‌کند تا برای طرف مقابل پوش بفرستد.
 *
 * اسکریپت خودش بررسی می‌کند که پیام واقعاً تازه است و همین کاربر فرستاده‌اش، پس این
 * درخواست فقط یک زنگ است. خطای شبکه هیچ‌وقت به کاربر نشان داده نمی‌شود و ارسال پیام
 * را هم کند یا خراب نمی‌کند.
 */
object PushTrigger {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun notifyPeer(chatId: String, messageId: String) {
        if (PushConfig.URL.isBlank() || chatId.isBlank()) return
        val user = FirebaseAuth.getInstance().currentUser ?: return
        user.getIdToken(false).addOnSuccessListener { result ->
            val idToken = result.token ?: return@addOnSuccessListener
            scope.launch { post(idToken, chatId, messageId) }
        }
    }

    private fun post(idToken: String, chatId: String, messageId: String) {
        runCatching {
            val body = JSONObject()
                .put("secret", PushConfig.SECRET)
                .put("idToken", idToken)
                .put("chatId", chatId)
                .put("messageId", messageId)
                .toString()
            val connection = URL(PushConfig.URL).openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code in 300..399) {
                // Apps Script جواب doPost را با یک ریدایرکت به googleusercontent می‌دهد و
                // HttpURLConnection خودش برای POST دنبالش نمی‌رود؛ خودمان می‌رویم.
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (!location.isNullOrBlank()) read(location)
                return
            }
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            stream?.use { it.readBytes() }
            connection.disconnect()
        }
    }

    /** خواندن جواب نهایی؛ فقط برای اینکه درخواست کامل شود، خطایش مهم نیست. */
    private fun read(location: String) {
        runCatching {
            val connection = URL(location).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            stream?.use { it.readBytes() }
            connection.disconnect()
        }
    }
}
