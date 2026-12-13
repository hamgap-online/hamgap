package online.hamgap.app.ui.chat

import online.hamgap.app.data.Message
import online.hamgap.app.util.formatDayLabel
import online.hamgap.app.util.sameDay
import java.util.Date

enum class DeliveryStatus { PENDING, SENT, SEEN }

/** One line of the chat list: either a day separator or a message with its grouping info. */
sealed interface ChatRow {
    val key: String
}

data class DayRow(val label: String, val stamp: Long) : ChatRow {
    override val key: String get() = "day_$stamp"
}

data class MsgRow(
    val message: Message,
    val mine: Boolean,
    val firstInGroup: Boolean,
    val lastInGroup: Boolean,
    val status: DeliveryStatus
) : ChatRow {
    override val key: String get() = message.id
}

private const val GROUP_GAP_MS = 5 * 60 * 1000L

/**
 * Turns the raw messages into rows. The result is newest first because the chat list is drawn
 * with reverseLayout, which keeps the newest message pinned above the keyboard.
 */
fun buildRows(messages: List<Message>, myUid: String?, peerRead: Date?): List<ChatRow> {
    val out = ArrayList<ChatRow>(messages.size + 8)
    for (i in messages.indices) {
        val m = messages[i]
        val prev = messages.getOrNull(i - 1)
        val next = messages.getOrNull(i + 1)
        val at = m.createdAt ?: Date()
        val prevAt = prev?.let { it.createdAt ?: at }
        val nextAt = next?.let { it.createdAt ?: at }

        val newDay = prevAt == null || !sameDay(prevAt, at)
        if (newDay) out.add(DayRow(at.formatDayLabel(), at.time))

        val startsGroup = newDay ||
            prev!!.senderId != m.senderId ||
            at.time - prevAt!!.time > GROUP_GAP_MS
        val endsGroup = next == null ||
            next.senderId != m.senderId ||
            !sameDay(at, nextAt!!) ||
            nextAt.time - at.time > GROUP_GAP_MS

        val mine = m.senderId == myUid
        val status = when {
            !mine -> DeliveryStatus.SENT
            m.pending -> DeliveryStatus.PENDING
            peerRead != null && !at.after(peerRead) -> DeliveryStatus.SEEN
            else -> DeliveryStatus.SENT
        }
        out.add(MsgRow(m, mine, startsGroup, endsGroup, status))
    }
    out.reverse()
    return out
}
