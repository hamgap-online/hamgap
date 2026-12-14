package online.hamgap.app.data

import com.google.firebase.firestore.DocumentSnapshot

/**
 * محتوای تب کشف: بنرهای تبلیغاتی و آیتم‌های آن (مینی‌اپلیکیشن‌ها و «محبوب‌ترین‌ها»).
 *
 * هر دو مجموعه را اپ مدیریت هم‌گپ می‌نویسد و این اپ فقط می‌خواند. اگر مجموعه خالی
 * باشد یا خواندنش اجازه نداشته باشد، [DiscoverDefaults] جای آن را می‌گیرد تا تب
 * هیچ‌وقت خالی و بی‌استفاده نماند.
 */
data class DiscoverBanner(
    val id: String = "",
    /** لینک تصویر کارت؛ اگر خالی باشد کارت با گرادیان خود اپ کشیده می‌شود. */
    val imageUrl: String = "",
    val title: String = "",
    val subtitle: String = "",
    /** لینکی که با کلیک روی کارت باز می‌شود؛ یا یک آدرس اینترنتی یا کلید یک بخش داخلی. */
    val link: String = "",
    val order: Int = 0
)

/** یک مینی‌اپلیکیشن یا یک کارت «محبوب‌ترین‌ها». */
data class DiscoverItem(
    val id: String = "",
    /** [SECTION_MINI_APP] یا [SECTION_POPULAR]. */
    val section: String = SECTION_MINI_APP,
    val name: String = "",
    val description: String = "",
    /** گروه نمایشی مینی‌اپلیکیشن‌ها؛ مثل «ارتباط» یا «حساب من». */
    val category: String = "",
    /** کلید آیکن آماده‌ی اپ؛ مثل chat یا invite. */
    val iconKey: String = "",
    /** تصویر آیکن؛ وقتی پر باشد به‌جای آیکن آماده نشان داده می‌شود. */
    val iconUrl: String = "",
    /** رنگ کاشی آیکن به شکل #RRGGBB؛ خالی یعنی رنگ برند. */
    val colorHex: String = "",
    /** [TARGET_INTERNAL] یا [TARGET_EXTERNAL]. */
    val targetType: String = TARGET_INTERNAL,
    /** کلید بخش داخلی یا آدرس اینترنتی. */
    val target: String = "",
    val order: Int = 0
) {
    val isPopular: Boolean get() = section == SECTION_POPULAR

    val isExternal: Boolean get() = targetType == TARGET_EXTERNAL

    /** آیکن آماده دارد یا تصویر؛ برای پنهان‌کردن کاشی خالی. */
    val hasIcon: Boolean get() = iconUrl.isNotBlank() || iconKey.isNotBlank()

    companion object {
        const val SECTION_MINI_APP = "miniapp"
        const val SECTION_POPULAR = "popular"
        const val TARGET_INTERNAL = "internal"
        const val TARGET_EXTERNAL = "external"
    }
}

/** یک خواندن کامل از تب کشف. */
data class DiscoverContent(
    val banners: List<DiscoverBanner> = emptyList(),
    val items: List<DiscoverItem> = emptyList()
)

fun DocumentSnapshot.toDiscoverBanner(): DiscoverBanner = DiscoverBanner(
    id = id,
    imageUrl = getString("imageUrl").orEmpty(),
    title = getString("title").orEmpty(),
    subtitle = getString("subtitle").orEmpty(),
    link = getString("link").orEmpty(),
    order = (getLong("order") ?: 0L).toInt()
)

fun DocumentSnapshot.toDiscoverItem(): DiscoverItem = DiscoverItem(
    id = id,
    section = getString("section")?.takeIf { it.isNotBlank() }
        ?: DiscoverItem.SECTION_MINI_APP,
    name = getString("name").orEmpty(),
    description = getString("description").orEmpty(),
    category = getString("category").orEmpty(),
    iconKey = getString("iconKey").orEmpty(),
    iconUrl = getString("iconUrl").orEmpty(),
    colorHex = getString("color")?.takeIf { it.isNotBlank() }
        ?: getString("colorHex").orEmpty(),
    targetType = getString("targetType")?.takeIf { it.isNotBlank() }
        ?: DiscoverItem.TARGET_INTERNAL,
    target = getString("target").orEmpty(),
    order = (getLong("order") ?: 0L).toInt()
)
