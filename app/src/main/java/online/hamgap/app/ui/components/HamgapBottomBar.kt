package online.hamgap.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import online.hamgap.app.R
import online.hamgap.app.ui.nav.Routes
import online.hamgap.app.util.fa

/** One item of the bottom bar. A null icon means the profile avatar is drawn instead. */
data class BottomTab(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector? = null
)

val bottomTabs = listOf(
    BottomTab(Routes.CHATS, R.string.chats, Icons.Outlined.ChatBubbleOutline),
    BottomTab(Routes.CONTACTS, R.string.contacts, Icons.Outlined.People),
    BottomTab(Routes.SETTINGS, R.string.settings, Icons.Outlined.Settings),
    BottomTab(Routes.PROFILE, R.string.profile, null)
)

/**
 * Floating tab bar shaped like Telegram's: a rounded card hovering above the system
 * navigation bar, four tabs, the last one is the profile photo.
 */
@Composable
fun HamgapBottomBar(
    currentRoute: String?,
    myName: String,
    myPhoto: String?,
    chatsBadge: Int,
    onSelect: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier.height(70.dp)
            ) {
                bottomTabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { if (!selected) onSelect(tab.route) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = Color.Transparent,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        icon = {
                            if (tab.icon == null) {
                                ProfileTabAvatar(name = myName, photo = myPhoto, selected = selected)
                            } else if (tab.route == Routes.CHATS && chatsBadge > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge {
                                            Text(if (chatsBadge > 99) "+۹۹" else chatsBadge.fa())
                                        }
                                    }
                                ) {
                                    Icon(tab.icon, contentDescription = null)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = null)
                            }
                        },
                        label = {
                            Text(
                                text = stringResource(tab.label),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileTabAvatar(name: String, photo: String?, selected: Boolean) {
    val ring = if (selected) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    } else {
        Modifier
    }
    Box(modifier = Modifier.size(26.dp).then(ring).clip(CircleShape)) {
        Avatar(name = name, size = 26.dp, photoUrl = photo)
    }
}
