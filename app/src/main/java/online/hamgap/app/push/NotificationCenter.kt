package online.hamgap.app.push

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import online.hamgap.app.MainActivity
import online.hamgap.app.R
import online.hamgap.app.util.readNotificationsEnabled
import online.hamgap.app.util.readPeerMuted

/**
 * ساخت و مدیریت اعلان پیام‌ها، شبیه واتساپ: هر گفت‌وگو اعلان خودش را دارد و پیام‌های
 * پشت‌سرهم همان گفت‌وگو زیر هم می‌نشینند.
 *
 * اعلان در این حالت‌ها نشان داده نمی‌شود: اعلان‌ها خاموش باشند، آن گفت‌وگو بی‌صدا شده
 * باشد، یا همان گفت‌وگو همین حالا روی صفحه باز باشد.
 */
object NotificationCenter {

    const val CHANNEL_MESSAGES = "messages"

    /** پیام‌های عمومی مدیریت کانال جدا دارند تا کاربر بتواند فقط آن‌ها را خاموش کند. */
    const val CHANNEL_ANNOUNCEMENTS = "announcements"

    const val EXTRA_CHAT_ID = "push_chat_id"
    const val EXTRA_PEER_UID = "push_peer_uid"
    const val EXTRA_ANNOUNCEMENTS = "push_announcements"

    private const val GROUP = "online.hamgap.app.MESSAGES"
    private const val SUMMARY_ID = 1
    private const val HISTORY_LIMIT = 6
    private const val HISTORY_WINDOW_MS = 30 * 60 * 1000L

    /** گفت‌وگویی که همین حالا روی صفحه باز است. */
    @Volatile
    var openChatId: String? = null

    /** اپ در پیش‌زمینه است؟ */
    @Volatile
    var foreground: Boolean = false

    private class Entry(val sender: String, val text: String, val at: Long)

    private val history = HashMap<String, MutableList<Entry>>()
    private val shownMessage = HashMap<String, String>()

    /**
     * کانال‌های اعلان؛ اندروید ۸ به بالا باید یک‌بار ساخته شوند.
     *
     * دو کانال هست: «پیام‌ها» برای گفت‌وگوها و «اطلاعیه‌ها» برای پیام عمومی مدیریت.
     * جدا بودنشان یعنی کاربر می‌تواند یکی را خاموش کند و دیگری روشن بماند.
     */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_MESSAGES) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_MESSAGES,
                    context.getString(R.string.notification_channel_messages),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_messages_desc)
                    enableVibration(true)
                    setShowBadge(true)
                }
            )
        }
        if (manager.getNotificationChannel(CHANNEL_ANNOUNCEMENTS) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ANNOUNCEMENTS,
                    context.getString(R.string.notification_channel_announcements),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_announcements_desc)
                    enableVibration(true)
                    setShowBadge(true)
                }
            )
        }
    }

    fun show(
        context: Context,
        chatId: String,
        peerUid: String,
        senderName: String,
        text: String,
        messageId: String
    ) {
        if (chatId.isBlank()) return
        ensureChannel(context)
        if (!readNotificationsEnabled(context)) return
        if (peerUid.isNotBlank() && readPeerMuted(context, peerUid)) return
        if (foreground && openChatId == chatId) return
        // یک پیام ممکن است دو بار برسد (مثلاً هم پوش و هم همگام‌سازی)؛ دوباره اعلان نکن.
        if (messageId.isNotBlank()) {
            if (shownMessage[chatId] == messageId) return
            shownMessage[chatId] = messageId
        }

        val name = senderName.ifBlank { context.getString(R.string.app_name) }
        val body = text.ifBlank { context.getString(R.string.notification_new_message) }
        val now = System.currentTimeMillis()

        val entries = history.getOrPut(chatId) { mutableListOf() }
        entries.add(Entry(name, body, now))
        while (entries.size > HISTORY_LIMIT) entries.removeAt(0)
        entries.removeAll { now - it.at > HISTORY_WINDOW_MS }

        val me = Person.Builder().setName(context.getString(R.string.app_name)).build()
        val style = NotificationCompat.MessagingStyle(me)
        entries.forEach { entry ->
            style.addMessage(entry.text, entry.at, Person.Builder().setName(entry.sender).build())
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setStyle(style)
            .setContentTitle(name)
            .setContentText(body)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen(now)
            .setShowWhen(true)
            .setGroup(GROUP)
            .setContentIntent(openChatIntent(context, chatId, peerUid, chatId.hashCode()))
            .build()

        post(context, chatId.hashCode(), notification)
        post(context, SUMMARY_ID, summary(context))
    }

    /**
     * پیام عمومی مدیریت: اعلان در کانال «اطلاعیه‌ها» می‌نشیند و با زدن روی آن صفحه‌ی
     * اطلاعیه‌ها باز می‌شود. اگر پیام لینک داشته باشد، دکمه‌ی «باز کردن لینک» هم
     * کنارش می‌آید.
     *
     * بی‌صدا کردن یک گفت‌وگو روی این اعلان اثری ندارد، ولی کلید کلی اعلان‌های اپ
     * (تنظیمات → حریم خصوصی) و اجازه‌ی اندروید روی آن هم اثر می‌گذارد.
     */
    fun showBroadcast(
        context: Context,
        broadcastId: String,
        title: String,
        body: String,
        link: String
    ) {
        ensureChannel(context)
        if (!readNotificationsEnabled(context)) return
        val heading = title.ifBlank { context.getString(R.string.notification_broadcast_title) }
        val text = body.ifBlank { context.getString(R.string.notification_broadcast_body) }
        val id = ("b:" + broadcastId.ifBlank { heading }).hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_ANNOUNCEMENTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(heading)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(openAnnouncementsIntent(context, id))
        if (link.isNotBlank()) {
            val action = webIntent(context, link, ("l:" + broadcastId).hashCode())
            if (action != null) {
                builder.addAction(0, context.getString(R.string.announcements_open_link), action)
            }
        }
        post(context, id, builder.build())
    }

    /** اعلان‌های یک گفت‌وگو را پاک می‌کند؛ وقتی همان گفت‌وگو باز شد صدا زده می‌شود. */
    fun cancel(context: Context, chatId: String) {
        if (chatId.isBlank()) return
        history.remove(chatId)
        shownMessage.remove(chatId)
        runCatching { NotificationManagerCompat.from(context).cancel(chatId.hashCode()) }
        if (history.isEmpty()) {
            runCatching { NotificationManagerCompat.from(context).cancel(SUMMARY_ID) }
        }
    }

    private fun summary(context: Context): Notification {
        val chats = history.keys.size.coerceAtLeast(1)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            SUMMARY_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_new_message))
            .setContentText(context.getString(R.string.notification_summary, chats))
            .setAutoCancel(true)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setContentIntent(pending)
            .build()
    }

    private fun openChatIntent(
        context: Context,
        chatId: String,
        peerUid: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_PEER_UID, peerUid)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** زدن روی اعلان اطلاعیه: اپ باز می‌شود و صفحه‌ی اطلاعیه‌ها بالا می‌آید. */
    private fun openAnnouncementsIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ANNOUNCEMENTS, "1")
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** دکمه‌ی لینک: همان لینک در مرورگر گوشی باز می‌شود. */
    private fun webIntent(context: Context, url: String, requestCode: Int): PendingIntent? {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return null
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun post(context: Context, id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }
}
