package online.hamgap.app.ui.chat

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import online.hamgap.app.util.readPeerMuted
import online.hamgap.app.util.writePeerMuted
import online.hamgap.app.util.writePeerMutedFor

private const val HOUR = 3_600_000L

// رنگ‌ها نیمه‌شفاف‌اند تا روی تم روشن و تیره هر دو خوانا بمانند.
private val wallpaperColors = listOf(
    Color(0x4D4CAF50), Color(0x4D2196F3), Color(0x4DFF9800), Color(0x4D9C27B0), Color(0x4DE91E63)
)

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick
    )
}

/** منوی سه‌نقطه‌ی بالای گفت‌وگو. «بی‌صدا» زیرمنوی خودش را باز می‌کند. */
@Composable
fun ChatMenu(
    expanded: Boolean,
    peerUid: String,
    onDismiss: () -> Unit,
    onVideoCall: () -> Unit,
    onSearch: () -> Unit,
    onWallpaper: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var muteOpen by remember(expanded) { mutableStateOf(false) }
    val muted = remember(expanded) { readPeerMuted(context, peerUid) }
    fun pick(action: () -> Unit) {
        onDismiss()
        action()
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.widthIn(min = 230.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column {
                if (muteOpen) {
                    MenuItem("بازگشت", Icons.Outlined.ChevronRight) { muteOpen = false }
                    HorizontalDivider()
                    MenuItem("۱ ساعت", Icons.Outlined.Schedule) {
                        pick { writePeerMutedFor(context, peerUid, HOUR) }
                    }
                    MenuItem("۸ ساعت", Icons.Outlined.Schedule) {
                        pick { writePeerMutedFor(context, peerUid, 8 * HOUR) }
                    }
                    MenuItem("همیشه", Icons.Outlined.VolumeOff) {
                        pick { writePeerMuted(context, peerUid, true) }
                    }
                } else {
                    DropdownMenuItem(
                        text = { Text(if (muted) "صدادار" else "بی‌صدا") },
                        leadingIcon = {
                            Icon(
                                if (muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (!muted) Icon(Icons.Outlined.ChevronLeft, contentDescription = null)
                        },
                        onClick = {
                            if (muted) pick { writePeerMuted(context, peerUid, false) }
                            else muteOpen = true
                        }
                    )
                    HorizontalDivider(thickness = 6.dp)
                    MenuItem("تماس ویدیویی", Icons.Outlined.Videocam) { pick(onVideoCall) }
                    MenuItem("جستجو", Icons.Outlined.Search) { pick(onSearch) }
                    MenuItem("تغییر پس‌زمینه", Icons.Outlined.Wallpaper) { pick(onWallpaper) }
                    MenuItem("پاک کردن تاریخچه", Icons.Outlined.CleaningServices) { pick(onClear) }
                    MenuItem("حذف گفتگو", Icons.Outlined.DeleteOutline) { pick(onDelete) }
                }
            }
        }
    }
}

@Composable
fun ChatSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 8.dp, modifier = modifier.fillMaxWidth()) {
            TextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text("جستجو در گفت‌وگو") },
                trailingIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Outlined.Close, contentDescription = "بستن جستجو")
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        }
    }
}

@Composable
fun ChatWallpaper(value: String) {
    if (value.isBlank()) return
    if (value.startsWith("color:")) {
        val color = wallpaperColors.getOrNull(value.removePrefix("color:").toIntOrNull() ?: -1) ?: return
        Box(Modifier.fillMaxSize().background(color))
    } else {
        AsyncImage(
            model = value,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun WallpaperDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            // بدون این مجوز، عکس بعد از بستن اپ دیگر خوانده نمی‌شود.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onPick(uri.toString())
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تغییر پس‌زمینه") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    wallpaperColors.forEachIndexed { index, color ->
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(color.copy(alpha = 0.8f))
                                .clickable { onPick("color:$index") }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = {
                        gallery.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) { Text("انتخاب عکس از گالری") }
            }
        },
        confirmButton = { TextButton(onClick = { onPick("") }) { Text("پیش‌فرض") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(action, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
