package online.hamgap.app.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** گفت‌وگویی که باید از روی اعلان باز شود. */
data class PushOpen(val chatId: String, val peerUid: String)

/**
 * پل بین اعلان و رابط کاربری.
 *
 * اعلان یک Intent به `MainActivity` می‌فرستد؛ اکتیویتی فقط همین‌جا درخواست را می‌گذارد
 * و ناوبری Compose وقتی آماده بود آن را برمی‌دارد. این‌طور اگر کاربر هنوز وارد نشده
 * باشد، درخواست تا رسیدن به لیست چت‌ها نگه داشته می‌شود.
 */
object PushRouter {
    private val _pending = MutableStateFlow<PushOpen?>(null)
    val pending: StateFlow<PushOpen?> = _pending.asStateFlow()

    /** کاربر روی اعلان یک «اطلاعیه» زده و باید صفحه‌ی اطلاعیه‌ها باز شود. */
    private val _announcements = MutableStateFlow(false)
    val announcements: StateFlow<Boolean> = _announcements.asStateFlow()

    fun requestAnnouncements() {
        _announcements.value = true
    }

    fun consumeAnnouncements() {
        _announcements.value = false
    }

    fun request(chatId: String, peerUid: String) {
        if (chatId.isBlank()) return
        _pending.value = PushOpen(chatId, peerUid)
    }

    /** بعد از رفتن به گفت‌وگو پاک می‌شود تا با هر ترکیب دوباره اجرا نشود. */
    fun consume() {
        _pending.value = null
    }
}
