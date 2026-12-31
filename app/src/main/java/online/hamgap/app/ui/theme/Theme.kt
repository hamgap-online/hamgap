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
    primary = Color(0xFF3069EC),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0A1F52),
    secondary = Color(0xFF5A87F0),
    background = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    onBackground = Color(0xFF10141D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10141D),
    surfaceVariant = Color(0xFFEDF1FA),
    onSurfaceVariant = Color(0xFF545B6B),
    outlineVariant = Color(0xFFDDE3F1),
    error = Color(0xFFB3261E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3069EC),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1E46A8),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFF7DA2F5),
    background = Color(0xFF0B0F18),
    onBackground = Color(0xFFE6EAF5),
    surface = Color(0xFF141A26),
    onSurface = Color(0xFFE6EAF5),
    surfaceVariant = Color(0xFF1F2738),
    onSurfaceVariant = Color(0xFFB7BFD3),
    outlineVariant = Color(0xFF2A344A),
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
    background = Color(0xFFFFFFFF),
    bubbleOther = Color(0xFFF1F2F5),
    onBubbleOther = Color(0xFF10141D),
    bubbleMineStart = Color(0xFF3069EC),
    bubbleMineEnd = Color(0xFF2A5FD9),
    onBubbleMine = Color(0xFFFFFFFF),
    tickSeen = Color(0xFFC4E4FF)
)

private val DarkChat = ChatColors(
    background = Color(0xFF0B0F18),
    bubbleOther = Color(0xFF1B2333),
    onBubbleOther = Color(0xFFE6EAF5),
    bubbleMineStart = Color(0xFF3069EC),
    bubbleMineEnd = Color(0xFF2857C9),
    onBubbleMine = Color(0xFFF5F8FF),
    tickSeen = Color(0xFFC4E4FF)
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
