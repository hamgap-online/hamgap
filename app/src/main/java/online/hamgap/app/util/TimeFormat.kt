package online.hamgap.app.util

import java.util.Calendar
import java.util.Date

private val monthNames = arrayOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
)

/** Western digits to Persian digits. */
fun String.toPersianDigits(): String {
    val out = StringBuilder(length)
    for (c in this) out.append(if (c in '0'..'9') ('۰' + (c - '0')) else c)
    return out.toString()
}

fun Int.fa(): String = toString().toPersianDigits()

/** Gregorian to Jalali. Returns (year, month, day). */
fun toJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
        ((gy2 + 399) / 400) + gd + gdm[gm - 1]
    var jy = -1595 + (33 * (days / 12053))
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
        jy += (days - 1) / 365
        days = (days - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (days < 186) {
        jm = 1 + days / 31
        jd = 1 + days % 31
    } else {
        jm = 7 + (days - 186) / 30
        jd = 1 + (days - 186) % 30
    }
    return Triple(jy, jm, jd)
}

private fun Calendar.jalali(): Triple<Int, Int, Int> =
    toJalali(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))

private fun Date.cal(): Calendar = Calendar.getInstance().also { it.time = this }

private fun Calendar.dayKey(): Int = get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR)

/**
 * ساعت ۱۲ ساعته با ق.ظ / ب.ظ، مثل «۹:۰۵ ب.ظ». دقیقه دو رقمی است، ساعت نه، و نیمه‌شب
 * ۱۲ ق.ظ و ظهر ۱۲ ب.ظ حساب می‌شود.
 */
private fun clock(c: Calendar): String {
    val hour24 = c.get(Calendar.HOUR_OF_DAY)
    val hour = when (val h = hour24 % 12) {
        0 -> 12
        else -> h
    }
    val minute = "%02d".format(c.get(Calendar.MINUTE))
    val suffix = if (hour24 < 12) "ق.ظ" else "ب.ظ"
    return "$hour:$minute $suffix".toPersianDigits()
}

/** Days since [other] at calendar-day granularity (0 = same day). */
private fun daysBetween(later: Calendar, earlier: Calendar): Int {
    val a = later.clone() as Calendar
    val b = earlier.clone() as Calendar
    listOf(a, b).forEach {
        it.set(Calendar.HOUR_OF_DAY, 12)
        it.set(Calendar.MINUTE, 0)
        it.set(Calendar.SECOND, 0)
        it.set(Calendar.MILLISECOND, 0)
    }
    return ((a.timeInMillis - b.timeInMillis) / 86_400_000L).toInt()
}

/** Time of a message bubble: ۹:۰۵ ب.ظ */
fun Date?.formatMessageTime(): String = this?.let { clock(it.cal()) }.orEmpty()

/** Chat list stamp: time today, "دیروز", weekday inside a week, otherwise short Jalali date. */
fun Date?.formatChatTime(): String {
    if (this == null) return ""
    val then = cal()
    val now = Calendar.getInstance()
    return when (val diff = daysBetween(now, then)) {
        0 -> clock(then)
        1 -> "دیروز"
        in 2..6 -> weekday(then)
        else -> {
            val (y, m, d) = then.jalali()
            if (diff < 0) clock(then) else "${y.fa()}/${m.fa()}/${d.fa()}"
        }
    }
}

private fun weekday(c: Calendar): String = when (c.get(Calendar.DAY_OF_WEEK)) {
    Calendar.SATURDAY -> "شنبه"
    Calendar.SUNDAY -> "یکشنبه"
    Calendar.MONDAY -> "دوشنبه"
    Calendar.TUESDAY -> "سه‌شنبه"
    Calendar.WEDNESDAY -> "چهارشنبه"
    Calendar.THURSDAY -> "پنجشنبه"
    else -> "جمعه"
}

/** Separator between days inside a chat. */
fun Date.formatDayLabel(): String {
    val then = cal()
    val now = Calendar.getInstance()
    return when (daysBetween(now, then)) {
        0 -> "امروز"
        1 -> "دیروز"
        else -> {
            val (y, m, d) = then.jalali()
            val thisYear = now.jalali().first
            val base = "${d.fa()} ${monthNames[m - 1]}"
            if (y == thisYear) base else "$base ${y.fa()}"
        }
    }
}

fun sameDay(a: Date, b: Date): Boolean = a.cal().dayKey() == b.cal().dayKey()

/** "آنلاین" / "آخرین بازدید ..." for the chat header, or empty when hidden or unknown. */
fun lastSeenLabel(lastSeen: Date?, hidden: Boolean, online: Boolean): String {
    if (online) return "آنلاین"
    if (hidden || lastSeen == null) return ""
    val then = lastSeen.cal()
    val now = Calendar.getInstance()
    val minutes = ((now.timeInMillis - then.timeInMillis) / 60_000L).toInt()
    return when {
        minutes < 1 -> "آنلاین"
        minutes < 60 -> "آخرین بازدید ${minutes.fa()} دقیقه پیش"
        else -> when (daysBetween(now, then)) {
            0 -> "آخرین بازدید امروز ${clock(then)}"
            1 -> "آخرین بازدید دیروز ${clock(then)}"
            else -> {
                val (_, m, d) = then.jalali()
                "آخرین بازدید ${d.fa()} ${monthNames[m - 1]}"
            }
        }
    }
}
