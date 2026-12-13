package online.hamgap.app.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import online.hamgap.app.R

/** Theme choice made by the user, kept on the device. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Persian label of a theme choice, shared by the profile summary and the settings screen. */
@Composable
fun ThemeMode.label(): String = stringResource(
    when (this) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
)

private const val PREFS = "hamgap_prefs"
private const val KEY_THEME = "theme_mode"

fun readThemeMode(context: Context): ThemeMode {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null)
    return runCatching { ThemeMode.valueOf(raw.orEmpty()) }.getOrDefault(ThemeMode.SYSTEM)
}

fun writeThemeMode(context: Context, mode: ThemeMode) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_THEME, mode.name)
        .apply()
}

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.SYSTEM }
val LocalThemeModeSetter = staticCompositionLocalOf<(ThemeMode) -> Unit> { {} }
