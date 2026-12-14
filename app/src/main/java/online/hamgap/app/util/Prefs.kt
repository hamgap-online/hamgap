package online.hamgap.app.util

import android.content.Context

private const val PREFS = "hamgap_prefs"
private const val KEY_HIDE_LAST_SEEN = "hide_last_seen"
private const val KEY_MUTED_PEER = "muted_peer_"

fun readHideLastSeen(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HIDE_LAST_SEEN, false)

fun writeHideLastSeen(context: Context, hidden: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(KEY_HIDE_LAST_SEEN, hidden).apply()
}

/** اعلان‌های یک گفت‌وگو خاموش شده یا نه؛ روی همین گوشی ذخیره می‌شود. */
fun readPeerMuted(context: Context, peerUid: String): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_MUTED_PEER + peerUid, false)

fun writePeerMuted(context: Context, peerUid: String, muted: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(KEY_MUTED_PEER + peerUid, muted).apply()
}

private const val KEY_NOTIFICATIONS = "notifications_enabled"

/** اعلان پیام‌های تازه روشن است یا خاموش؛ پیش‌فرض روشن است. */
fun readNotificationsEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_NOTIFICATIONS, true)

fun writeNotificationsEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
}

private const val KEY_DISMISSED_UPDATE = "dismissed_update"

/** کدام نسخه را کاربر یک‌بار بست تا کارت به‌روزرسانی دوباره برایش باز نشود. */
fun readDismissedUpdate(context: Context): Int =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt(KEY_DISMISSED_UPDATE, 0)

fun writeDismissedUpdate(context: Context, versionCode: Int) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putInt(KEY_DISMISSED_UPDATE, versionCode).apply()
}
