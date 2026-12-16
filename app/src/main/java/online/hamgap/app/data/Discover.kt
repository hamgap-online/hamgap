package online.hamgap.app.data

import com.google.firebase.firestore.DocumentSnapshot

/**
 * محتوای تب کشف: بنرهای تبلیغاتی و آیتم‌های آن (مینی‌اپلیکیشن‌ها و «محبوب‌ترین‌ها»).
 *
 * هر دو مجموعه را اپ مدیریت هم‌گپ می‌نویسد و این اپ فقط می‌خواند. اگر مجموعه خالی
 * باشد یا خواندنش ممکن نباشد، چیزی نشان داده نمی‌شود.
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

/**
 * یک فیلم در صفحه‌ی سینما.
 *
 * مدیر در پنل، بخش «سینما» را پر می‌کند و اپ فقط می‌خواند. بنری که مقصدش سینماست،
 * همین صفحه را باز می‌کند.
 */
data class CinemaFilm(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    /** پوستر عمودی فیلم؛ کارت‌ها با همین کشیده می‌شوند. */
    val posterUrl: String = "",
    /** لینک پخش داخل خود اپ (بدون مرورگر). */
    val videoUrl: String = "",
    val year: String = "",
    val genre: String = "",
    val order: Int = 0
) {
    /** «۲۰۲۴ · اکشن» برای زیر عنوان. */
    val meta: String get() = listOf(year, genre).filter { it.isNotBlank() }.joinToString(" · ")

    /**
     * فیلم کوتاه است یا نه؛ از دسته‌ی فیلم خوانده می‌شود تا مدیر بدون فیلد تازه،
     * با گذاشتن دسته‌ی «کوتاه» فیلم را در تب کوتاه ببیند.
     */
    val isShort: Boolean
        get() = genre.contains("کوتاه") || genre.contains("short", ignoreCase = true)
}

fun DocumentSnapshot.toCinemaFilm(): CinemaFilm = CinemaFilm(
    id = id,
    title = getString("title").orEmpty(),
    description = getString("description").orEmpty(),
    posterUrl = getString("posterUrl").orEmpty(),
    videoUrl = getString("videoUrl").orEmpty(),
    year = getString("year").orEmpty(),
    genre = getString("genre").orEmpty(),
    order = (getLong("order") ?: 0L).toInt()
)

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
