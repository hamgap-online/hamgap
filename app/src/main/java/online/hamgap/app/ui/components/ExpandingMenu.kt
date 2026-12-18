package online.hamgap.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

// منحنی نرم باز شدن: شروع سریع و فرود آرام، شبیه منوی تلگرام.
private val ExpandOpenEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** کارتی که از گوشه‌ی بالا-راستِ جای کارت مبدأ تا اندازه‌ی کامل باز می‌شود. */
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
 * منوی بازشونده‌ی مشترک: همان کارت گردِ مبدأ (مثلاً سه‌نقطه) نرم بزرگ می‌شود و گزینه‌ها از
 * همان‌جا باز می‌شوند، با همان رنگ کارت.
 *
 * منو پنجره‌ی جدا (Popup) نیست؛ روی خود صفحه کشیده می‌شود تا دقیقاً روی کارت بنشیند و سایه‌ی
 * مستطیلی پنجره (گوشه‌های تیره) پیدا نشود. پس باید آخرین فرزندِ جعبه‌ی تمام‌صفحه باشد.
 * [anchor] جای کارت مبدأ در پنجره است (با onGloballyPositioned و positionInWindow).
 * گوشه‌ی بالا-راست منو روی گوشه‌ی بالا-راست [anchor] می‌نشیند.
 */
@Composable
fun ExpandingMenu(
    expanded: Boolean,
    anchor: Rect,
    onDismiss: () -> Unit,
    width: Dp = 208.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(false) }

    // منو تا پایان انیمیشن بسته‌شدن روی صفحه می‌ماند.
    LaunchedEffect(expanded) {
        if (expanded) {
            shown = true
            progress.animateTo(1f, tween(durationMillis = 320, easing = ExpandOpenEasing))
        } else if (shown) {
            progress.animateTo(0f, tween(durationMillis = 200, easing = FastOutLinearInEasing))
            shown = false
        }
    }
    BackHandler(enabled = expanded) { onDismiss() }
    if (!shown) return

    var origin by remember { mutableStateOf(Offset.Zero) }
    val cardWidthPx = with(density) { width.roundToPx() }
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
                    .offset {
                        IntOffset(
                            x = (anchor.right - origin.x).roundToInt() - cardWidthPx,
                            y = (anchor.top - origin.y).roundToInt()
                        )
                    }
                    .width(width)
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
                    .animateContentSize(tween(durationMillis = 220, easing = ExpandOpenEasing))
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
                        content()
                    }
                }
            }
        }
    }
}

/** یک ردیف منوی [ExpandingMenu]: آیکون سمت راست، نوشته‌ی فارسی کنارش. */
@Composable
fun ExpandingMenuItem(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = onClick
    )
}
