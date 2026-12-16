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
    const val CINEMA = "cinema"

    /** کلیدهای قابل انتخاب، به ترتیب نمایش در پنل مدیریت. */
    val all: List<String> = listOf(CHATS, CONTACTS, INVITE, PROFILE, SETTINGS, CINEMA)

    /**
     * آدرسی که مرورگر داخلی اپ می‌تواند باز کند؛ `null` یعنی مقصد یک اسکیم دیگر است
     * (`tg:`، `mailto:`، `tel:` و مانند آن) و باید به اپ بیرونی سپرده شود.
     *
     * آدرس بدون پروتکل مثل `example.com` با https کامل می‌شود.
     */
    fun webUrlOf(target: String): String? {
        val clean = target.trim()
        if (clean.isEmpty()) return null
        val scheme = SCHEME.find(clean)?.groupValues?.get(1)?.lowercase()
        return when {
            scheme == null -> "https://$clean"
            scheme == "http" || scheme == "https" -> clean
            // «example.com:8080/...» اسکیم نیست؛ پورت است.
            PORT_LIKE.find(clean) != null -> "https://$clean"
            else -> null
        }
    }

    /** مسیر اپ برای یک کلید داخلی؛ `null` یعنی این کلید جزو بخش‌های اپ نیست. */
    fun routeOf(target: String): String? = when (target.trim().lowercase()) {
        CHATS -> Routes.CHATS
        CONTACTS -> Routes.CONTACTS
        INVITE -> Routes.INVITE
        PROFILE -> Routes.PROFILE
        SETTINGS -> Routes.SETTINGS
        CINEMA -> Routes.CINEMA
        else -> null
    }

    private val SCHEME = Regex("^([a-zA-Z][a-zA-Z0-9+.\\-]*):")
    private val PORT_LIKE = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*:\\d")
}
