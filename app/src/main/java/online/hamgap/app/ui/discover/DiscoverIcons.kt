package online.hamgap.app.ui.discover

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * آیکن‌های آماده‌ای که مدیر می‌تواند برای هر مینی‌اپ یا کارت انتخاب کند.
 *
 * کلیدها همان چیزی هستند که در فیلد `iconKey` ذخیره می‌شوند؛ پس با عوض‌شدن اپ
 * هم پایدار می‌مانند. کلید ناشناخته به آیکن پیش‌فرض «همه‌ی امکانات» می‌رسد.
 */
private val discoverIcons: Map<String, ImageVector> = mapOf(
    "chat" to Icons.Outlined.ChatBubbleOutline,
    "people" to Icons.Outlined.People,
    "person" to Icons.Outlined.Person,
    "invite" to Icons.Outlined.PersonAdd,
    "settings" to Icons.Outlined.Settings,
    "search" to Icons.Outlined.Search,
    "explore" to Icons.Outlined.Explore,
    "star" to Icons.Outlined.StarOutline,
    "shield" to Icons.Outlined.Shield,
    "palette" to Icons.Outlined.Palette,
    "info" to Icons.Outlined.Info,
    "link" to Icons.Outlined.Link,
    "gift" to Icons.Outlined.CardGiftcard,
    "bookmark" to Icons.Outlined.BookmarkBorder,
    "camera" to Icons.Outlined.PhotoCamera,
    "wallet" to Icons.Outlined.AccountBalanceWallet,
    "game" to Icons.Outlined.SportsEsports,
    "news" to Icons.Outlined.Newspaper,
    "support" to Icons.Outlined.SupportAgent,
    "bot" to Icons.Outlined.SmartToy,
    "map" to Icons.Outlined.Map,
    "music" to Icons.Outlined.MusicNote,
    "video" to Icons.Outlined.PlayCircleOutline,
    "cloud" to Icons.Outlined.Cloud,
    "lock" to Icons.Outlined.Lock,
    "school" to Icons.Outlined.School,
    "shop" to Icons.Outlined.ShoppingBag,
    "tools" to Icons.Outlined.Handyman,
    "translate" to Icons.Outlined.Translate,
    "weather" to Icons.Outlined.WbSunny,
    "qr" to Icons.Outlined.QrCode2,
    "calendar" to Icons.Outlined.CalendarMonth,
    "apps" to Icons.Outlined.Apps
)

fun discoverIcon(key: String): ImageVector =
    discoverIcons[key.trim().lowercase()] ?: Icons.Outlined.Apps

/** رنگ کاشی آیکن از رشته‌ی #RRGGBB؛ هر مقدار نامعتبری به رنگ برند برمی‌گردد. */
fun discoverColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return fallback
    return runCatching { Color(android.graphics.Color.parseColor("#$clean")) }
        .getOrDefault(fallback)
}
