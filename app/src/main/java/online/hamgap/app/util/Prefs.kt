package online.hamgap.app.util

import android.content.Context

private const val PREFS = "hamgap_prefs"
private const val KEY_HIDE_LAST_SEEN = "hide_last_seen"

fun readHideLastSeen(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HIDE_LAST_SEEN, false)

fun writeHideLastSeen(context: Context, hidden: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(KEY_HIDE_LAST_SEEN, hidden).apply()
}
