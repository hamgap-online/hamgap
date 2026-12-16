package online.hamgap.app.ui.nav

import android.net.Uri

/**
 * Routes of the app. The first four are the bottom bar tabs.
 *
 * Settings is no longer a tab: it opens from the summary card inside the profile
 * screen, so it stays a normal pushed screen with a back arrow.
 */
object Routes {
    const val CHATS = "chats"
    const val CONTACTS = "contacts"
    const val DISCOVER = "discover"
    const val PROFILE = "profile"

    /** Pushed from the profile screen, not a tab. */
    const val SETTINGS = "settings"

    /** Pushed from the profile screen: name, bio, email and username. */
    const val EDIT_INFO = "edit_info"

    /** Pushed from the edit info page: change the @username. */
    const val USERNAME = "username"

    /** Pushed from the contacts tab: share the app with friends. */
    const val INVITE = "invite"

    /**
     * «پیام جدید»: از دکمه‌ی بالای تب گفت‌وگوها باز می‌شود و بالای فهرست، دو راه
     * ساختن گروه و کانال را نشان می‌دهد و پایینش مخاطب‌ها را.
     */
    const val NEW_MESSAGE = "new_message"

    /** ساختن گروه یا کانال تازه؛ {kind} یا `group` است یا `channel`. */
    const val CREATE_CHAT = "create/{kind}"

    fun createChat(kind: String) = "create/$kind"

    /**
     * در گفت‌وگوی گروه و کانال «طرف مقابل» وجود ندارد، ولی مسیر چت یک شناسه‌ی
     * نفر دوم می‌خواهد؛ این نشانه جایش می‌نشیند تا مسیر عوض نشود.
     */
    const val NO_PEER = "-"

    /** اطلاعات گروه یا کانال: اعضا، ترک کردن، و برای سازنده ویرایش. */
    const val GROUP_INFO = "group/{chatId}"
    const val GROUP_EDIT = "group/{chatId}/edit"
    const val GROUP_ADD = "group/{chatId}/add"

    fun groupInfo(chatId: String) = "group/$chatId"
    fun groupEdit(chatId: String) = "group/$chatId/edit"
    fun groupAdd(chatId: String) = "group/$chatId/add"

    /** صفحه‌ی لینک گروه و کانال: پیش‌نمایش و عضویت. */
    const val JOIN = "join/{link}"

    fun join(link: String) = "join/$link"

    /** صفحه‌ی تمام‌صفحه‌ی حساب مسدود؛ از مسیرهای معمول جداست و راه برگشت ندارد. */
    const val BANNED = "banned"

    /**
     * صفحه‌ی سینما: با کلیک روی بنری باز می‌شود که در پنل مدیریت مقصدش «سینما» ست
     * شده است. تمام‌صفحه و بدون وب‌ویو.
     */
    const val CINEMA = "cinema"

    const val CHAT = "chat/{chatId}/{peerUid}"

    fun chat(chatId: String, peerUid: String) = "chat/$chatId/$peerUid"

    /** پروفایل کاربر مقابل؛ با لمس کارت بالای گفت‌وگو باز می‌شود. */
    const val PEER_PROFILE = "peer/{peerUid}"

    fun peerProfile(peerUid: String) = "peer/$peerUid"

    /**
     * مرورگر داخلی مینی‌اپ‌ها: لینک و عنوانش به‌صورت پارامتر مسیر می‌آیند تا هر کارت
     * کشف بتواند بدون باز کردن کروم، همان صفحه را تمام‌صفحه داخل اپ نشان دهد.
     */
    const val MINI_APP = "miniapp?url={url}&title={title}"

    fun miniApp(url: String, title: String = "") =
        "miniapp?url=${Uri.encode(url)}&title=${Uri.encode(title)}"

    val tabs = listOf(CHATS, CONTACTS, DISCOVER, PROFILE)
}
