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
     * صفحه‌ی سینما: با کلیک روی بنری باز می‌شود که در پنل مدیریت مقصدش «سینما» ست
     * شده است. تمام‌صفحه و بدون وب‌ویو.
     */
    const val CINEMA = "cinema"

    /** صفحه‌ی «پیام جدید»: با دکمه‌ی شناور فهرست گفت‌وگوها باز می‌شود. */
    const val NEW_MESSAGE = "new_message"

    /** انتخاب اعضا و نام برای گروه تازه. */
    const val NEW_GROUP = "new_group"

    /**
     * «تنظیمات گروه» پیش از ساخت (عمومی یا خصوصی و لینکش). نام و اعضا از صفحه‌ی قبل
     * می‌آیند و گروه فقط با ✓ همین صفحه ساخته می‌شود؛ پس این‌ها در ViewModel مشترک
     * نیستند و از [GroupDraft] خوانده می‌شوند.
     */
    const val GROUP_SETTINGS = "group_settings"

    const val CHAT = "chat/{chatId}/{peerUid}"

    fun chat(chatId: String, peerUid: String) = "chat/$chatId/$peerUid"

    /** پروفایل کاربر مقابل؛ با لمس کارت بالای گفت‌وگو باز می‌شود. */
    const val PEER_PROFILE = "peer/{peerUid}"

    fun peerProfile(peerUid: String) = "peer/$peerUid"

    /** صفحه‌ی اطلاعات گروه؛ با لمس کارت بالای گفت‌وگوی گروهی باز می‌شود. */
    const val GROUP_PROFILE = "group/{chatId}"

    fun groupProfile(chatId: String) = "group/$chatId"

    /** ویرایش و مدیریت گروه (فقط سازنده)؛ با قلم صفحه‌ی اطلاعات گروه باز می‌شود. */
    const val GROUP_EDIT = "group_edit/{chatId}"

    fun groupEdit(chatId: String) = "group_edit/$chatId"

    /**
     * مرورگر داخلی مینی‌اپ‌ها: لینک و عنوانش به‌صورت پارامتر مسیر می‌آیند تا هر کارت
     * کشف بتواند بدون باز کردن کروم، همان صفحه را تمام‌صفحه داخل اپ نشان دهد.
     */
    const val MINI_APP = "miniapp?url={url}&title={title}"

    fun miniApp(url: String, title: String = "") =
        "miniapp?url=${Uri.encode(url)}&title=${Uri.encode(title)}"

    val tabs = listOf(CHATS, CONTACTS, DISCOVER, PROFILE)
}
