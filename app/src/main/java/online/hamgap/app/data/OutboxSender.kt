package online.hamgap.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import online.hamgap.app.ServiceLocator
import java.io.File

/**
 * ارسال پیوست‌های مانده در سطح خود اپ، بی آنکه چت باز باشد.
 *
 * چت باز هم صف خودش را می‌فرستد؛ این شیء برای وقتی است که کاربر از چت بیرون رفته یا
 * اپ تازه باز شده. هر دو مسیر از نگهبان [Outbox.claim] استفاده می‌کنند، پس یک فایل
 * هرگز دو بار نمی‌رود.
 *
 * خطای اینترنت چیزی را پاک نمی‌کند: ردیف می‌ماند تا دفعه‌ی بعد (برگشتن اینترنت یا
 * باز شدن دوباره‌ی اپ). فقط ارسال موفق یا خطای برگشت‌ناپذیر ردیف را برمی‌دارد.
 */
object OutboxSender {

    /** هر چه مانده را می‌فرستد و تعداد ارسال‌شده‌ها را برمی‌گرداند. */
    suspend fun sendAll(context: Context): Int {
        val repository = ServiceLocator.chatRepository
        if (repository.currentUid() == null) return 0

        val items = withContext(Dispatchers.IO) { Outbox.listAll(context) }
        var sent = 0
        for (item in items) {
            if (!Outbox.claim(item.localId)) continue
            try {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { File(item.bytesFile).readBytes() }.getOrNull()
                }
                if (bytes == null || bytes.isEmpty()) {
                    withContext(Dispatchers.IO) { Outbox.remove(context, item.localId) }
                    continue
                }
                val result = when (item.type) {
                    Message.TYPE_IMAGE -> repository.sendImage(
                        item.chatId, item.peerUid, item.peerName, bytes, item.width, item.height,
                        onFailure = {}
                    )
                    Message.TYPE_VOICE -> repository.sendVoice(
                        item.chatId, item.peerUid, item.peerName, bytes, item.fileName, item.mime,
                        item.durationMs, item.waveform, onFailure = {}
                    )
                    Message.TYPE_VIDEO -> repository.sendVideo(
                        item.chatId, item.peerUid, item.peerName, bytes, item.fileName, item.mime,
                        onFailure = {}
                    )
                    else -> repository.sendFile(
                        item.chatId, item.peerUid, item.peerName, bytes, item.fileName, item.mime,
                        onFailure = {}
                    )
                }
                val failure = result.exceptionOrNull()
                when {
                    failure == null -> {
                        withContext(Dispatchers.IO) { Outbox.remove(context, item.localId) }
                        sent++
                    }
                    // اینترنت نبود: ردیف می‌ماند برای دفعه‌ی بعد.
                    failure is NetworkFailure -> Unit
                    // فایل بزرگ، خراب یا حساب نبودن: تلاش دوباره فایده ندارد.
                    else -> withContext(Dispatchers.IO) { Outbox.remove(context, item.localId) }
                }
            } finally {
                Outbox.release(item.localId)
            }
        }
        return sent
    }
}
