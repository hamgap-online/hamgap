package online.hamgap.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * پیام‌های FCM همین‌جا می‌رسند.
 *
 * دو نوع پوش داریم:
 *  - پیام گفت‌وگو: سرور آن را «داده‌ای» می‌فرستد (بدون بخش notification) تا خود اپ
 *    تصمیم بگیرد اعلان نشان بدهد یا نه؛ همان پیامی که گفت‌وگوش باز است اعلان نمی‌گیرد.
 *  - اعلان عمومی مدیر: با بخش notification می‌آید. وقتی اپ بسته است خود اندروید آن را
 *    نشان می‌دهد و این تابع صدا زده نمی‌شود؛ وقتی اپ باز است همین‌جا نشانش می‌دهیم.
 */
class HamgapMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        PushTokens.remember(this, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val chatId = data["chatId"].orEmpty()
        if (chatId.isNotBlank()) {
            NotificationCenter.show(
                context = this,
                chatId = chatId,
                peerUid = data["peerUid"].orEmpty(),
                senderName = data["senderName"].orEmpty(),
                text = data["text"].orEmpty(),
                messageId = data["messageId"].orEmpty()
            )
            return
        }

        val note = message.notification
        if (data["type"] == "broadcast" || note != null) {
            NotificationCenter.showAnnouncement(
                context = this,
                announcementId = data["announcementId"].orEmpty(),
                title = note?.title ?: data["title"].orEmpty(),
                body = note?.body ?: data["body"].orEmpty()
            )
        }
    }
}
