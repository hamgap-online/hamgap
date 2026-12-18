package online.hamgap.app.ui.chat

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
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

// منحنی نرم باز شدن: شروع سریع و فرود آرام، شبیه منوی تلگرام.
private val MenuOpenEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val MenuWidth = 208.dp

/** کارتی که از گوشه‌ی بالا-راست (جای کارت تماس و سه‌نقطه) تا اندازه‌ی کامل باز می‌شود. */
private class ExpandingCardShape(
    private val progress: Float,
    private val startWidth: Float,
    private val startHeight: Float,
    private val radius: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = lerp(minOf(startWidth, size.width), size.width, progress)
        val height = lerp(minOf(startHeight, size.height), size.height, progress)
        val corner = minOf(radius, minOf(width, height) / 2f)
        return Outline.Rounded(
            RoundRect(
                left = size.width - width,
                top = 0f,
                right = size.width,
                bottom = height,
                cornerRadius = CornerRadius(corner, corner)
            )
        )
    }
}

/**
 * منوی سه‌نقطه‌ی بالای گفت‌وگو. «بی‌صدا» زیرمنوی خودش را باز می‌کند.
 * مثل تلگرام: همان کارت تماس/سه‌نقطه نرم بزرگ می‌شود و گزینه‌ها از همان‌جا باز می‌شوند.
 *
 * منو پنجره‌ی جدا (Popup) نیست؛ روی خود صفحه‌ی گفت‌وگو و بالای همه‌چیز کشیده می‌شود تا
 * دقیقاً روی کارت بنشیند و سایه‌ی مستطیلی پنجره (گوشه‌های تیره) پیدا نشود. پس باید آخرین
 * فرزندِ جعبه‌ی تمام‌صفحه‌ی گفت‌وگو باشد. [anchor] جای کارت تماس و سه‌نقطه در پنجره است.
 */
@Composable
fun ChatMenu(
    expanded: Boolean,
    peerUid: String,
    anchor: Rect,
    onDismiss: () -> Unit,
    onVideoCall: () -> Unit,
    onSearch: () -> Unit,
    onWallpaper: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(false) }

    // منو تا پایان انیمیشن بسته‌شدن روی صفحه می‌ماند.
    LaunchedEffect(expanded) {
        if (expanded) {
            shown = true
            progress.animateTo(1f, tween(durationMillis = 320, easing = MenuOpenEasing))
        } else if (shown) {
            progress.animateTo(0f, tween(durationMillis = 200, easing = FastOutLinearInEasing))
            shown = false
        }
    }
    BackHandler(enabled = expanded) { onDismiss() }
    if (!shown) return

    var muteOpen by remember(shown) { mutableStateOf(false) }
    val muted = remember(shown) { readPeerMuted(context, peerUid) }
    fun pick(action: () -> Unit) {
        onDismiss()
        action()
    }

    var origin by remember { mutableStateOf(Offset.Zero) }
    val cardWidthPx = with(density) { MenuWidth.roundToPx() }
    val cornerPx = with(density) { 24.dp.toPx() }
    val shadowPx = with(density) { 8.dp.toPx() }
    val surface = MaterialTheme.colorScheme.surface

    // ریشه‌ی صفحه راست‌به‌چپ است و offset در RTL افقی را برعکس می‌کند؛ پس جای‌گذاری با
    // مختصات مطلق پنجره در محیط چپ‌به‌راست انجام می‌شود. گزینه‌ها پایین‌تر دوباره RTL‌اند.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            .then(
                if (expanded) {
                    Modifier.pointerInput(Unit) { detectTapGestures { onDismiss() } }
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                // گوشه‌ی بالا-راست منو دقیقاً روی گوشه‌ی بالا-راست کارت تماس/سه‌نقطه است.
                .offset {
                    IntOffset(
                        x = (anchor.right - origin.x).roundToInt() - cardWidthPx,
                        y = (anchor.top - origin.y).roundToInt()
                    )
                }
                .width(MenuWidth)
                .graphicsLayer {
                    shape = ExpandingCardShape(
                        progress = progress.value,
                        startWidth = anchor.width,
                        startHeight = anchor.height,
                        radius = cornerPx
                    )
                    clip = true
                    shadowElevation = shadowPx
                }
                // باید بعد از graphicsLayer باشد: animateContentSize محتوا را می‌بُرد و اگر
                // پیش از آن بیاید، سایه‌ی کارت را هم به مستطیل می‌برد (گوشه‌های خاکستری).
                .animateContentSize(tween(durationMillis = 220, easing = MenuOpenEasing))
                .background(surface)
                // لمس داخل کارت نباید منو را ببندد.
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    modifier = Modifier.graphicsLayer {
                        // گزینه‌ها کمی دیرتر پیدا می‌شوند تا کارت اول جا باز کند.
                        alpha = ((progress.value - 0.15f) / 0.5f).coerceIn(0f, 1f)
                    }
                ) {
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
