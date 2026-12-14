package online.hamgap.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import online.hamgap.app.R

/** رنگ تیک آبی حساب‌های تأییدشده. */
val VerifiedBlue = Color(0xFF1D9BF0)

private const val BADGE = "verified_badge"

/** بالا بردن تیک کنار نام چپ‌به‌راست، به نسبت اندازه‌ی فونت (حدود ۱۰ درصد). */
private const val LTR_LIFT_RATIO = 0.10f

/**
 * آیا این حرف از خط‌های راست‌به‌چپ است؟ (عربی، فارسی، دری، پشتو، اردو و عبری)
 *
 * فقط همین بازه‌ها را راست‌به‌چپ می‌شماریم؛ لاتین، سیریلیک، چینی و بقیه چپ‌به‌راست‌اند،
 * پس نام روسی یا انگلیسی هر دو یک‌جور رفتار می‌گیرند.
 */
private fun Char.isRtlLetter(): Boolean =
    this in '\u0590'..'\u05FF' || this in '\u0600'..'\u06FF' ||
        this in '\u0750'..'\u077F' || this in '\u08A0'..'\u08FF' ||
        this in '\uFB50'..'\uFDFF' || this in '\uFE70'..'\uFEFF'

/** آیا نام با خط راست‌به‌چپ شروع می‌شود؟ نامی که حرف ندارد راست‌به‌چپ حساب می‌شود. */
private fun String.isRtlName(): Boolean {
    val first = firstOrNull { it.isLetter() } ?: return true
    return first.isRtlLetter()
}

/**
 * تیک آبی کنار نام حساب تأییدشده.
 *
 * فقط اپ مدیریت می‌تواند این وضعیت را روی `users/{uid}.verified` بگذارد؛ خود کاربر
 * نمی‌تواند. قوانین Firestore همین را تضمین می‌کنند.
 */
@Composable
fun VerifiedBadge(size: Dp = 15.dp, modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = stringResource(R.string.verified_account),
        tint = VerifiedBlue,
        modifier = modifier.size(size)
    )
}

/**
 * نام حساب همراه تیک آبی، هر دو در یک خط متن.
 *
 * تیک «محتوای درون‌خطی» است و با `PlaceholderVerticalAlign.TextCenter` دقیقاً وسط
 * ارتفاع متن می‌نشیند. اگر تیک کنار `Text` در یک `Row` گذاشته شود، به‌خاطر فاصله‌ی
 * خط (lineHeight) کمی پایین‌تر از متن دیده می‌شود؛ این‌جا همان اتفاق نمی‌افتد.
 * اندازه‌ی تیک هم با `em` است، پس با بزرگ و کوچک شدن فونت هم‌اندازه‌ی متن می‌ماند.
 */
@Composable
fun VerifiedName(
    text: String,
    style: TextStyle,
    verified: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    // جهت پایه‌ی متن را صریح با جهت چیدمان یکی می‌کنیم تا جای تیک و جای علامت‌هایی
    // مثل «@» قطعی باشد و به حدس‌های دوجهته‌ی متن وابسته نماند.
    val layoutRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val baseStyle = style.copy(
        textDirection = if (layoutRtl) TextDirection.Rtl else TextDirection.Ltr
    )

    if (!verified) {
        Text(
            text = text,
            modifier = modifier,
            style = baseStyle,
            color = color,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow
        )
        return
    }

    val nameRtl = remember(text) { text.isRtlName() }
    // تیک همیشه آخرِ نام می‌نشیند، نه اول آن: کنار نام لاتین سمت راست نام، کنار نام
    // فارسی سمت چپ نام. وقتی خط نام با جهت پایه‌ی متن یکی نیست، برای رسیدن به همین
    // نتیجه تیک را پیش از نام می‌گذاریم، چون در متن راست‌به‌چپ اولین چیز سمت راست
    // می‌نشیند.
    val badgeFirst = nameRtl != layoutRtl
    val ltrName = !nameRtl
    val density = LocalDensity.current
    val fontSize = style.fontSize.takeOrElse { 16.sp }
    val lift = with(density) { (fontSize.toPx() * LTR_LIFT_RATIO).toDp() }
    val annotated = remember(text, badgeFirst) {
        buildAnnotatedString {
            if (badgeFirst) {
                appendInlineContent(BADGE, "\u2714")
                append(text)
            } else {
                append(text)
                appendInlineContent(BADGE, "\u2714")
            }
        }
    }

    Text(
        text = annotated,
        modifier = modifier,
        style = baseStyle,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        inlineContent = mapOf(
            BADGE to InlineTextContent(
                Placeholder(
                    // کمی پهن‌تر از خود تیک تا فاصله‌ی نام و تیک از دل متن دربیاید.
                    width = 1.3.em,
                    height = 1.em,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = stringResource(R.string.verified_account),
                        tint = VerifiedBlue,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f)
                            .offset(y = if (ltrName) -lift else 0.dp)
                    )
                }
            }
        )
    )
}
