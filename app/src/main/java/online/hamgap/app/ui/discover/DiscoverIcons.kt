package online.hamgap.app.ui.discover

import online.hamgap.app.ui.theme.AppIcons
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * آیکن‌های آماده‌ای که مدیر می‌تواند برای هر مینی‌اپ یا کارت انتخاب کند.
 *
 * کلیدها همان چیزی هستند که در فیلد `iconKey` ذخیره می‌شوند؛ پس با عوض‌شدن اپ
 * هم پایدار می‌مانند. کلید ناشناخته به آیکن پیش‌فرض «همه‌ی امکانات» می‌رسد.
 */
private val discoverIcons: Map<String, ImageVector> = mapOf(
    "chat" to AppIcons.ChatBubbleOutline,
    "people" to AppIcons.People,
    "person" to AppIcons.Person,
    "invite" to AppIcons.PersonAdd,
    "settings" to AppIcons.Settings,
    "search" to AppIcons.Search,
    "explore" to AppIcons.Explore,
    "star" to AppIcons.StarOutline,
    "shield" to AppIcons.Shield,
    "palette" to AppIcons.Palette,
    "info" to AppIcons.Info,
    "link" to AppIcons.Link,
    "gift" to AppIcons.CardGiftcard,
    "bookmark" to AppIcons.BookmarkBorder,
    "camera" to AppIcons.PhotoCamera,
    "wallet" to AppIcons.AccountBalanceWallet,
    "game" to AppIcons.SportsEsports,
    "news" to AppIcons.Newspaper,
    "support" to AppIcons.SupportAgent,
    "bot" to AppIcons.SmartToy,
    "map" to AppIcons.Map,
    "music" to AppIcons.MusicNote,
    "video" to AppIcons.PlayCircleOutline,
    "cloud" to AppIcons.Cloud,
    "lock" to AppIcons.Lock,
    "school" to AppIcons.School,
    "shop" to AppIcons.ShoppingBag,
    "tools" to AppIcons.Handyman,
    "translate" to AppIcons.Translate,
    "weather" to AppIcons.WbSunny,
    "qr" to AppIcons.QrCode2,
    "calendar" to AppIcons.CalendarMonth,
    "apps" to AppIcons.Apps
)

fun discoverIcon(key: String): ImageVector =
    discoverIcons[key.trim().lowercase()] ?: AppIcons.Apps

/** رنگ کاشی آیکن از رشته‌ی #RRGGBB؛ هر مقدار نامعتبری به رنگ برند برمی‌گردد. */
fun discoverColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return fallback
    return runCatching { Color(android.graphics.Color.parseColor("#$clean")) }
        .getOrDefault(fallback)
}
