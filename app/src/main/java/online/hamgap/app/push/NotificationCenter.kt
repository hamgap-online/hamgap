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

    /** اعلان‌های عمومی مدیر؛ از پیام‌ها جدا است تا کاربر بتواند جدا خاموشش کند. */
    const val CHANNEL_ANNOUNCEMENTS = "announcements"
    const val EXTRA_CHAT_ID = "push_chat_id"
    const val EXTRA_PEER_UID = "push_peer_uid"

    private const val GROUP = "online.hamgap.app.MESSAGES"
    private const val SUMMARY_ID = 1
    private const val HISTORY_LIMIT = 6
    private const val HISTORY_WINDOW_MS = 30 * 60 * 1000L
    private const val ANNOUNCEMENT_LIMIT = 40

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
     * هر کانال جدا ساخته می‌شود: کانال اعلان عمومی بعداً اضافه شد و نباید به‌خاطر
     * وجود کانال پیام‌ها ساخته‌نشده بماند.
     */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_MESSAGES) == null) {
            val channel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_messages_desc)
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(CHANNEL_ANNOUNCEMENTS) == null) {
            val channel = NotificationChannel(
                CHANNEL_ANNOUNCEMENTS,
                context.getString(R.string.notification_channel_announcements),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_announcements_desc)
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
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
     * اعلان عمومی مدیر: یک اعلان مستقل که با زدن روی آن خود اپ باز می‌شود.
     *
     * اگر اعلان‌ها در تنظیمات خاموش باشد، این هم نمی‌آید. تکرار یک اعلان (مثلاً رسیدن
     * دوباره از شبکه‌ی اطمینان) با شناسه‌اش شناخته و دوباره نشان داده نمی‌شود.
     */
    fun showAnnouncement(
        context: Context,
        announcementId: String,
        title: String,
        body: String
    ) {
        ensureChannel(context)
        if (!readNotificationsEnabled(context)) return
        if (title.isBlank() && body.isBlank()) return

        val id = announcementId.ifBlank { (title + body).hashCode().toString() }
        if (announcementIds.putIfAbsent(id, true) != null) return
        trimAnnouncements()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ANNOUNCEMENTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.ifBlank { context.getString(R.string.notification_announcement) })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(pending)
            .build()

        post(context, id.hashCode(), notification)
    }

    /** اعلان‌های دیده‌شده‌ی همین اجرا؛ برای جلوگیری از تکرار و بی‌نهایت‌شدن حافظه. */
    private val announcementIds = HashMap<String, Boolean>()

    private fun trimAnnouncements() {
        if (announcementIds.size <= ANNOUNCEMENT_LIMIT) return
        announcementIds.keys.take(announcementIds.size - ANNOUNCEMENT_LIMIT)
            .forEach { announcementIds.remove(it) }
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
