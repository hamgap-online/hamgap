package online.hamgap.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * پیام‌های FCM همین‌جا می‌رسند.
 *
 * سرور پیام را «داده‌ای» می‌فرستد (بدون بخش notification) تا خود اپ تصمیم بگیرد اعلان
 * نشان بدهد یا نه؛ همان پیامی که گفت‌وگویش باز است اعلان نمی‌گیرد.
 */
class HamgapMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        PushTokens.remember(this, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        // پیام عمومی مدیریت مسیر جدا دارد: گفت‌وگو ندارد و اعلانش در کانال اطلاعیه‌ها می‌نشیند.
        if (data["type"] == "broadcast") {
            NotificationCenter.showBroadcast(
                context = this,
                broadcastId = data["broadcastId"].orEmpty(),
                title = data["title"].orEmpty(),
                body = data["body"].orEmpty(),
                link = data["link"].orEmpty()
            )
            return
        }
        val chatId = data["chatId"].orEmpty()
        if (chatId.isBlank()) return
        NotificationCenter.show(
            context = this,
            chatId = chatId,
            peerUid = data["peerUid"].orEmpty(),
            senderName = data["senderName"].orEmpty(),
            text = data["text"].orEmpty(),
            messageId = data["messageId"].orEmpty()
        )
    }
}
