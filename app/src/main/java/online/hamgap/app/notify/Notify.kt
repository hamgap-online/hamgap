package online.hamgap.app.notify

import android.content.Context
import com.onesignal.OneSignal
import com.onesignal.notifications.INotificationClickEvent
import com.onesignal.notifications.INotificationClickListener
import com.onesignal.notifications.INotificationLifecycleListener
import com.onesignal.notifications.INotificationWillDisplayEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** گفت‌وگویی که کاربر با زدن روی اعلان باید ببیند. */
data class NotifyTarget(val chatId: String, val peerUid: String)

/**
 * یک جا برای همه‌ی کارهای OneSignal.
 *
 * شناسه‌ی هر کاربر در OneSignal همان uid فایربیس است، پس پل اعلان فقط external_id را
 * می‌داند و به توکن گوشی کاری ندارد. اگر همان گفت‌وگو باز باشد اعلانش نشان داده
 * نمی‌شود و زدن روی اعلان، مقصد را در [chat] یا [announcements] می‌گذارد تا Compose
 * صفحه‌اش را باز کند.
 */
object Notify {

    private val _chat = MutableStateFlow<NotifyTarget?>(null)
    val chat: StateFlow<NotifyTarget?> = _chat.asStateFlow()

    private val _announcements = MutableStateFlow(false)
    val announcements: StateFlow<Boolean> = _announcements.asStateFlow()

    /** گفت‌وگویی که همین حالا روی صفحه است؛ اعلانش نمایش داده نمی‌شود. */
    @Volatile
    private var openChatId: String? = null

    /** یک‌بار از `HamgapApp` صدا زده می‌شود. */
    fun install(context: Context) {
        OneSignal.initWithContext(context, NotifyConfig.APP_ID)

        OneSignal.Notifications.addForegroundLifecycleListener(
            object : INotificationLifecycleListener {
                override fun onWillDisplay(event: INotificationWillDisplayEvent) {
                    val data = event.notification.additionalData ?: return
                    if (data.optString("type") != "message") return
                    if (data.optString("chatId") == openChatId) event.preventDefault()
                }
            }
        )

        OneSignal.Notifications.addClickListener(object : INotificationClickListener {
            override fun onClick(event: INotificationClickEvent) {
                val data = event.notification.additionalData ?: return
                when (data.optString("type")) {
                    "message" -> {
                        val chatId = data.optString("chatId")
                        if (chatId.isNotBlank()) {
                            _chat.value = NotifyTarget(chatId, data.optString("peerUid"))
                        }
                    }
                    "broadcast" -> _announcements.value = true
                }
            }
        })
    }

    /** بعد از ورود: اعلان‌های این حساب به همین کاربر برسد. */
    fun login(uid: String) {
        if (uid.isNotBlank()) OneSignal.login(uid)
    }

    /** هنگام خروج: این گوشی دیگر اعلان حساب قبلی را نگیرد. */
    fun logout() {
        runCatching { OneSignal.logout() }
    }

    fun openChat(chatId: String?) {
        openChatId = chatId
    }

    fun consumeChat() {
        _chat.value = null
    }

    fun consumeAnnouncements() {
        _announcements.value = false
    }

    /** وضعیت کلید «اعلان‌ها» در تنظیمات. */
    fun enabled(): Boolean = runCatching { OneSignal.User.pushSubscription.optedIn }.getOrDefault(true)

    fun setEnabled(on: Boolean) {
        runCatching {
            if (on) OneSignal.User.pushSubscription.optIn()
            else OneSignal.User.pushSubscription.optOut()
        }
    }

    /** اجازه‌ی اعلان اندروید ۱۳ به بالا؛ اگر قبلاً داده شده کاری نمی‌کند. */
    suspend fun requestPermission() {
        runCatching {
            if (!OneSignal.Notifications.permission) {
                OneSignal.Notifications.requestPermission(true)
            }
        }
    }
}
