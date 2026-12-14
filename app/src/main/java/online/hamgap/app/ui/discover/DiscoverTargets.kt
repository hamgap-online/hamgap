package online.hamgap.app.ui.discover

import online.hamgap.app.ui.nav.Routes

/**
 * بخش‌های داخلی که یک مینی‌اپ یا بنر می‌تواند به آن‌ها اشاره کند.
 *
 * مدیر در پنل، به‌جای نوشتن مسیر فنی، یکی از همین کلیدها را انتخاب می‌کند؛ اگر
 * هم آدرس اینترنتی بدهد، همان در مرورگر باز می‌شود.
 */
object DiscoverTargets {

    const val CHATS = "chats"
    const val CONTACTS = "contacts"
    const val INVITE = "invite"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"

    /** کلیدهای قابل انتخاب، به ترتیب نمایش در پنل مدیریت. */
    val all: List<String> = listOf(CHATS, CONTACTS, INVITE, PROFILE, SETTINGS)

    /** مسیر اپ برای یک کلید داخلی؛ `null` یعنی این کلید جزو بخش‌های اپ نیست. */
    fun routeOf(target: String): String? = when (target.trim().lowercase()) {
        CHATS -> Routes.CHATS
        CONTACTS -> Routes.CONTACTS
        INVITE -> Routes.INVITE
        PROFILE -> Routes.PROFILE
        SETTINGS -> Routes.SETTINGS
        else -> null
    }
}
