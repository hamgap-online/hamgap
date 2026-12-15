package online.hamgap.app.notify

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import online.hamgap.app.data.Bridge
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * بعد از هر پیام، پل Apps Script را خبر می‌کند تا برای طرف مقابل اعلان بفرستد.
 *
 * کلید OneSignal این‌جا نیست؛ پل خودش با کلیدش اعلان را می‌فرستد و بررسی می‌کند که
 * همین کاربر آخرین فرستنده بوده است. خطای شبکه هیچ‌وقت به کاربر نشان داده نمی‌شود و
 * ارسال پیام را کند یا خراب نمی‌کند.
 */
object MessageNotifier {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun notifyPeer(chatId: String, messageId: String) {
        if (!Bridge.isConfigured || chatId.isBlank()) return
        val user = FirebaseAuth.getInstance().currentUser ?: return
        user.getIdToken(false).addOnSuccessListener { result ->
            val idToken = result.token ?: return@addOnSuccessListener
            scope.launch { post(idToken, chatId, messageId) }
        }
    }

    private fun post(idToken: String, chatId: String, messageId: String) {
        runCatching {
            val body = JSONObject()
                .put("secret", Bridge.SECRET)
                .put("action", "notify")
                .put("kind", "message")
                .put("idToken", idToken)
                .put("chatId", chatId)
                .put("messageId", messageId)
                .toString()
                .toByteArray()

            var target = URL(Bridge.ENDPOINT)
            var payload: ByteArray? = body
            var hops = 0
            while (hops < 5) {
                hops++
                val connection = (target.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    if (payload != null) {
                        requestMethod = "POST"
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    } else {
                        requestMethod = "GET"
                    }
                }
                try {
                    payload?.let { data -> connection.outputStream.use { it.write(data) } }
                    val code = connection.responseCode
                    if (code in 300..399) {
                        // Apps Script جواب doPost را با یک ریدایرکت می‌دهد و
                        // HttpURLConnection خودش برای POST دنبالش نمی‌رود.
                        val location = connection.getHeaderField("Location")
                        connection.disconnect()
                        if (location.isNullOrBlank()) return
                        target = URL(location)
                        payload = null
                        continue
                    }
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    stream?.use { it.readBytes() }
                } finally {
                    connection.disconnect()
                }
                return
            }
        }
    }
}
