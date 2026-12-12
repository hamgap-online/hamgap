package online.hamgap.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
private val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.US)

fun Date?.formatChatTime(): String {
    if (this == null) return ""
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { time = this@formatChatTime }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) timeFormat.format(this) else dateFormat.format(this)
}

fun Date?.formatMessageTime(): String = this?.let { timeFormat.format(it) }.orEmpty()
