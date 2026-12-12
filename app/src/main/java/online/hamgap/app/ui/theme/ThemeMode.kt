package online.hamgap.app.ui.theme

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

/** Theme choice made by the user, kept on the device. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
