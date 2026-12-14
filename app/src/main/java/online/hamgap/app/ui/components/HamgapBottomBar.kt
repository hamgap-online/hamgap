package online.hamgap.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateBottomPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import online.hamgap.app.R
import online.hamgap.app.ui.nav.Routes
import online.hamgap.app.util.fa

/** One item of the bottom bar. A null icon means the profile avatar is drawn instead. */
data class BottomTab(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector? = null
)

/**
 * Tabs in reading order. The app is RTL, so the first entry sits on the right edge:
 * profile, discover, contacts, chats.
 *
 * Settings is not a tab anymore: its summary lives inside the profile screen.
 */
val bottomTabs = listOf(
    BottomTab(Routes.PROFILE, R.string.profile, null),
    BottomTab(Routes.DISCOVER, R.string.discover, Icons.Outlined.Explore),
    BottomTab(Routes.CONTACTS, R.string.contacts, Icons.Outlined.People),
    BottomTab(Routes.CHATS, R.string.chats, Icons.Outlined.ChatBubbleOutline)
)

/**
 * فضای خالی پایین لیست‌ها تا آخرین کارت زیر نوار تب شناور نماند. نوار روی محتوا
 * می‌نشیند (نه در جای جدا)، پس خود لیست باید این فاصله را برای خودش بگذارد.
 */
@Composable
fun bottomBarSpace(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 84.dp

/**
 * Floating tab bar in the spirit of the Mini Bot app: a small soft pill that hovers
 * above the system navigation bar, with a tinted pill that slides under the active tab.
 * The right-most tab is the profile photo.
 */
@Composable
fun HamgapBottomBar(
    currentRoute: String?,
    myName: String,
    myPhoto: String?,
    chatsBadge: Int,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = bottomTabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            // A slightly narrower pill than the screen: the four slots shrink with it.
            .padding(horizontal = 28.dp)
            .padding(bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(5.dp)
            ) {
                val slot = maxWidth / bottomTabs.size
                val slide by animateDpAsState(
                    targetValue = slot * selectedIndex,
                    animationSpec = tween(durationMillis = 260),
                    label = "tab-slide"
                )

                Box(
                    modifier = Modifier
                        .padding(start = slide)
                        .width(slot)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(25.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f))
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        val tint = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(25.dp))
                                .clickable { if (!selected) onSelect(tab.route) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (tab.icon == null) {
                                    ProfileTabAvatar(
                                        name = myName,
                                        photo = myPhoto,
                                        selected = selected
                                    )
                                } else if (tab.route == Routes.CHATS && chatsBadge > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ) {
                                                Text(
                                                    text = if (chatsBadge > 99) "+۹۹" else chatsBadge.fa(),
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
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
                }
            }
        }
    }
}

@Composable
private fun ProfileTabAvatar(name: String, photo: String?, selected: Boolean) {
    val ring = if (selected) {
        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .size(24.dp)
            .then(ring)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Avatar(name = name, size = 24.dp, photoUrl = photo)
    }
}
