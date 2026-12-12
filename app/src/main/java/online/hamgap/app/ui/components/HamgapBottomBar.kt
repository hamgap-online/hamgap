package online.hamgap.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import online.hamgap.app.R
import online.hamgap.app.ui.nav.Routes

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
 * Bottom tab bar shaped like Telegram's: four tabs, the last one is the profile photo
 * so the account is always one tap away.
 */
@Composable
fun HamgapBottomBar(
    currentRoute: String?,
    myName: String,
    onSelect: (String) -> Unit
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        bottomTabs.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onSelect(tab.route) },
                icon = {
                    if (tab.icon == null) {
                        ProfileTabAvatar(name = myName, selected = selected)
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

@Composable
private fun ProfileTabAvatar(name: String, selected: Boolean) {
    val ring = if (selected) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    } else {
        Modifier
    }
    Box(modifier = Modifier.size(26.dp).then(ring).clip(CircleShape)) {
        Avatar(name = name, size = 26.dp)
    }
}
