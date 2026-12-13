package online.hamgap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import online.hamgap.app.R

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF04322E),
    secondary = Color(0xFF14B8A6),
    background = Color(0xFFF7FAF9),
    onBackground = Color(0xFF101817),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101817),
    surfaceVariant = Color(0xFFEDF2F1),
    onSurfaceVariant = Color(0xFF54605E),
    outlineVariant = Color(0xFFDDE6E4),
    error = Color(0xFFB3261E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF00332E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF2DD4BF),
    background = Color(0xFF0B1211),
    onBackground = Color(0xFFE6EFED),
    surface = Color(0xFF141C1B),
    onSurface = Color(0xFFE6EFED),
    surfaceVariant = Color(0xFF1F2A28),
    onSurfaceVariant = Color(0xFFB7C4C1),
    outlineVariant = Color(0xFF2A3735),
    error = Color(0xFFF2B8B5)
)

/** Colors that only the chat screen needs. */
data class ChatColors(
    val background: Color,
    val bubbleOther: Color,
    val onBubbleOther: Color,
    val bubbleMineStart: Color,
    val bubbleMineEnd: Color,
    val onBubbleMine: Color,
    val tickSeen: Color
)

private val LightChat = ChatColors(
    background = Color(0xFFE8F0EE),
    bubbleOther = Color(0xFFFFFFFF),
    onBubbleOther = Color(0xFF101817),
    bubbleMineStart = Color(0xFF0F766E),
    bubbleMineEnd = Color(0xFF0D9488),
    onBubbleMine = Color(0xFFFFFFFF),
    tickSeen = Color(0xFF9CF4E8)
)

private val DarkChat = ChatColors(
    background = Color(0xFF0B1211),
    bubbleOther = Color(0xFF1B2523),
    onBubbleOther = Color(0xFFE6EFED),
    bubbleMineStart = Color(0xFF0F766E),
    bubbleMineEnd = Color(0xFF0B857B),
    onBubbleMine = Color(0xFFF2FFFD),
    tickSeen = Color(0xFF9CF4E8)
)

val LocalChatColors = staticCompositionLocalOf { LightChat }

private val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_medium, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

private fun TextStyle.vz() = copy(fontFamily = Vazirmatn)

private fun appTypography(): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.vz(),
        displayMedium = base.displayMedium.vz(),
        displaySmall = base.displaySmall.vz(),
        headlineLarge = base.headlineLarge.vz().copy(fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.vz().copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.vz().copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.vz().copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleMedium = base.titleMedium.vz().copy(fontWeight = FontWeight.Medium),
        titleSmall = base.titleSmall.vz().copy(fontWeight = FontWeight.Medium, fontSize = 15.sp),
        bodyLarge = base.bodyLarge.vz().copy(fontSize = 16.sp, lineHeight = 26.sp),
        bodyMedium = base.bodyMedium.vz().copy(lineHeight = 22.sp),
        bodySmall = base.bodySmall.vz().copy(lineHeight = 18.sp),
        labelLarge = base.labelLarge.vz(),
        labelMedium = base.labelMedium.vz(),
        labelSmall = base.labelSmall.vz()
    )
}

@Composable
fun HamgapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalChatColors provides if (darkTheme) DarkChat else LightChat) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = appTypography(),
            content = content
        )
    }
}
