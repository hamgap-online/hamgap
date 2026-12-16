package online.hamgap.app.ui.cinema

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import online.hamgap.app.R
import online.hamgap.app.ui.components.HamgapTabBarShell

/**
 * چهار بخش سینما؛ همان جای چهار تب پایین اپ، فقط با نام و آیکن سینما.
 *
 * ترتیب، ترتیبِ خواندن است و اپ راست‌به‌چپ است؛ پس [HOME] سمت راست می‌نشیند و
 * [MINE] سمت چپ، دقیقاً مثل نوار پایین بقیه‌ی صفحه‌ها.
 */
enum class CinemaTab(
    @StringRes val label: Int,
    val icon: ImageVector
) {
    /** خانه‌ی سینما: فیلم شاخص و ردیف فیلم‌ها. */
    HOME(R.string.cinema_home, Icons.Outlined.Home),

    /** فیلم‌های کوتاه. */
    SHORTS(R.string.cinema_shorts, Icons.Outlined.SmartDisplay),

    /** مرور فیلم‌ها بر اساس دسته. */
    CATEGORIES(R.string.cinema_categories, Icons.Outlined.Category),

    /** فیلم‌هایی که کاربر باز کرده تا بعد ادامه دهد. */
    MINE(R.string.cinema_mine, Icons.Outlined.VideoLibrary)
}

/**
 * نوار پایین سینما: همان قرص شناور و همان قرص لغزنده‌ی نوار اصلی اپ، با چهار تب
 * سینما. اندازه، فاصله و رنگ‌ها از [HampgapTabBarShell] می‌آید تا با تب کشف و
 * بقیه‌ی صفحه‌ها یکی باشد.
 */
@Composable
fun CinemaTabBar(
    current: CinemaTab,
    onSelect: (CinemaTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = CinemaTab.entries
    HamgapTabBarShell(
        count = tabs.size,
        selectedIndex = tabs.indexOf(current).coerceAtLeast(0),
        onSelect = { index -> onSelect(tabs[index]) },
        modifier = modifier
    ) { index, selected, tint ->
        val tab = tabs[index]
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(tab.label),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 13.sp
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
                maxLines = 1
            )
        }
    }
}
