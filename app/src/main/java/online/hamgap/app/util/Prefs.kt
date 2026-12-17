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

private const val KEY_MUTED_UNTIL = "muted_until_"
private const val KEY_CLEARED_AT = "cleared_at_"
private const val KEY_WALLPAPER = "wallpaper_"

private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/** اعلان‌های یک گفت‌وگو خاموش شده یا نه (همیشه یا تا یک زمان مشخص). */
fun readPeerMuted(context: Context, peerUid: String): Boolean =
    prefs(context).getBoolean(KEY_MUTED_PEER + peerUid, false) ||
        prefs(context).getLong(KEY_MUTED_UNTIL + peerUid, 0L) > System.currentTimeMillis()

fun writePeerMuted(context: Context, peerUid: String, muted: Boolean) {
    prefs(context).edit()
        .putBoolean(KEY_MUTED_PEER + peerUid, muted)
        .remove(KEY_MUTED_UNTIL + peerUid)
        .apply()
}

fun writePeerMutedFor(context: Context, peerUid: String, millis: Long) {
    prefs(context).edit()
        .putBoolean(KEY_MUTED_PEER + peerUid, false)
        .putLong(KEY_MUTED_UNTIL + peerUid, System.currentTimeMillis() + millis)
        .apply()
}

/** پیام‌های قدیمی‌تر از این زمان روی همین گوشی نشان داده نمی‌شوند. */
fun readClearedAt(context: Context, chatId: String): Long =
    prefs(context).getLong(KEY_CLEARED_AT + chatId, 0L)

fun writeClearedAt(context: Context, chatId: String, at: Long) {
    prefs(context).edit().putLong(KEY_CLEARED_AT + chatId, at).apply()
}

/** خالی یعنی پیش‌فرض؛ «color:شماره» یا آدرس عکس گالری. */
fun readWallpaper(context: Context, chatId: String): String =
    prefs(context).getString(KEY_WALLPAPER + chatId, "").orEmpty()

fun writeWallpaper(context: Context, chatId: String, value: String) {
    prefs(context).edit().putString(KEY_WALLPAPER + chatId, value).apply()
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

private const val KEY_CINEMA_WATCHED = "cinema_watched"

/**
 * شناسه‌ی فیلم‌هایی که کاربر در سینما باز کرده؛ تازه‌ترین اول.
 *
 * «فیلم‌های من» همین فهرست است، پس با پاک‌شدن حافظه‌ی اپ خالی می‌شود و به حساب
 * کاربر هم گره نمی‌خورد.
 */
fun readCinemaWatched(context: Context): List<String> =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_CINEMA_WATCHED, "")
        .orEmpty()
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

fun writeCinemaWatched(context: Context, ids: List<String>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_CINEMA_WATCHED, ids.joinToString("\n"))
        .apply()
}

private const val KEY_HIDDEN_MESSAGES = "hidden_messages_"

/**
 * پیام‌هایی که کاربر فقط روی همین گوشی پنهان کرده است.
 *
 * پیام دیگران در Firestore تغییرناپذیر است، پس «حذف» برای آن‌ها فقط محلی است و
 * شناسه‌شان همین‌جا می‌ماند تا دوباره در چت دیده نشوند.
 */
fun readHiddenMessages(context: Context, chatId: String): Set<String> =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getStringSet(KEY_HIDDEN_MESSAGES + chatId, emptySet())
        .orEmpty()
        .toSet()

fun writeHiddenMessages(context: Context, chatId: String, ids: Set<String>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putStringSet(KEY_HIDDEN_MESSAGES + chatId, ids)
        .apply()
}
