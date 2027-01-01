package online.hamgap.app.ui.call

import online.hamgap.app.data.Errors
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.CallInvite
import online.hamgap.app.data.Message

/**
 * تماس صوتی جاری و زنگ ورودی؛ یک نسخه برای کل اپ.
 *
 * وضعیت اینجا با Compose state نگه داشته می‌شود، پس هر صفحه‌ای که آن را بخواند خودش
 * تازه می‌شود: زنگ ورودی روی هر صفحه‌ای که کاربر باشد می‌نشیند و صفحه‌ی تماس روی
 * همه‌چیز باز می‌شود.
 */
object CallController {

    /** تماسی که همین حالا در جریان است. */
    var active by mutableStateOf<ActiveCall?>(null)
        private set

    /** زنگی که به من رسیده و هنوز جواب نداده‌ام. */
    var incoming by mutableStateOf<CallInvite?>(null)
        private set

    /** پیامی که یک‌بار باید به کاربر نشان داده شود (رد شد، بی‌پاسخ ماند و…). */
    var notice by mutableStateOf<String?>(null)
        private set

    private val repository = ServiceLocator.callRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** لحظه‌ی وصل شدن صدا؛ مبنای مدت تماسی که در گفت‌وگو ثبت می‌شود. */
    private var connectedAt = 0L

    /** شناسه‌ی تماسی که ردیفش یک‌بار در چت نوشته شده، تا دو بار ثبت نشود. */
    private var loggedCallId: String? = null

    private var myUid: String? = null
    private var incomingJob: Job? = null
    private var outgoingJob: Job? = null
    private var timeoutJob: Job? = null

    /** با ورود کاربر یک‌بار صدا زده می‌شود؛ شنونده‌ی زنگ‌های ورودی را روشن می‌کند. */
    fun watch(uid: String) {
        if (myUid == uid && incomingJob?.isActive == true) return
        myUid = uid
        incomingJob?.cancel()
        incomingJob = scope.launch {
            repository.observeInvite(uid).collectLatest { invite ->
                if (invite == null) {
                    // سند پاک شد: یا تماس تمام شد یا زنگ لغو شد.
                    incoming = null
                    val current = active
                    if (current != null && !current.mine) {
                        notice = if (current.connected) "تماس پایان یافت" else null
                        active = null
                        timeoutJob?.cancel()
                    }
                    return@collectLatest
                }
                when {
                    invite.status == CallInvite.STATUS_DECLINED -> {
                        incoming = null
                        if (active?.invite?.callId == invite.callId) {
                            notice = "تماس رد شد"
                            active = null
                            timeoutJob?.cancel()
                            repository.clear(invite.calleeId)
                        }
                    }
                    invite.status == CallInvite.STATUS_ACTIVE -> {
                        incoming = null
                        val current = active
                        if (current != null && current.invite.callId == invite.callId) {
                            timeoutJob?.cancel()
                            if (!current.connected) connectedAt = System.currentTimeMillis()
                            active = current.copy(connected = true)
                        }
                    }
                    invite.isRinging && invite.calleeId == uid && invite.callerId != uid -> {
                        if (active == null) incoming = invite
                    }
                }
            }
        }
    }

    /** زنگ زدن به یک مخاطب. [callerName] همان نامی است که طرف مقابل می‌بیند. */
    fun call(chatId: String, peerUid: String, peerName: String, myName: String) {
        if (active != null) return
        scope.launch {
            val result = repository.invite(chatId, peerUid, peerName, myName)
            val invite = result.getOrElse {
                notice = Errors.friendly(it, "تماس ممکن نشد")
                return@launch
            }
            connectedAt = 0L
            loggedCallId = null
            active = ActiveCall(invite = invite, mine = true, connected = false)
            watchOutgoing(invite)
            startTimeout(invite)
        }
    }

    /** زنگ‌خورده دکمه‌ی سبز را می‌زند. */
    fun accept() {
        val invite = incoming ?: return
        incoming = null
        active = ActiveCall(invite = invite, mine = false, connected = true)
        scope.launch { repository.accept(invite.calleeId) }
    }

    /** زنگ‌خورده دکمه‌ی سرخ را می‌زند. */
    fun decline() {
        val invite = incoming ?: return
        incoming = null
        scope.launch { repository.decline(invite.calleeId) }
    }

    /** پایان تماس از هر طرف؛ سند پاک می‌شود و طرف مقابل هم می‌فهمد. */
    fun hangUp() {
        val current = active
        val ringing = incoming
        if (current != null) {
            logEnded(
                current,
                if (current.connected) Message.CALL_ANSWERED else Message.CALL_NO_ANSWER
            )
        }
        active = null
        incoming = null
        timeoutJob?.cancel()
        // اگر فقط زنگ ورودی بود، همان زنگ هم بسته می‌شود تا برای زنگ‌زننده بی‌پاسخ نماند.
        val calleeUid = current?.invite?.calleeId ?: ringing?.calleeId ?: myUid ?: return
        scope.launch { repository.clear(calleeUid) }
    }

    fun clearNotice() {
        notice = null
    }

    /**
     * ردیف تماس را در گفت‌وگو می‌نویسد.
     *
     * فقط زنگ‌زننده می‌نویسد تا هر تماس یک ردیف داشته باشد؛ برای همین تماس‌های
     * ورودی این‌جا هیچ چیزی ثبت نمی‌کنند و همان ردیف طرف مقابل را می‌بینند.
     */
    private fun logEnded(call: ActiveCall, status: String) {
        if (!call.mine) return
        if (loggedCallId == call.invite.callId) return
        loggedCallId = call.invite.callId
        val duration = if (status == Message.CALL_ANSWERED && connectedAt > 0) {
            System.currentTimeMillis() - connectedAt
        } else {
            0L
        }
        val invite = call.invite
        scope.launch {
            ServiceLocator.chatRepository.sendCallLog(
                chatId = invite.chatId,
                peerUid = invite.calleeId,
                peerName = invite.calleeName,
                status = status,
                durationMs = duration,
                onFailure = { }
            )
        }
    }

    /** وضعیت سند را دنبال می‌کند: پذیرفتن، رد شدن و پاک شدن. */
    private fun watchOutgoing(invite: CallInvite) {
        outgoingJob?.cancel()
        outgoingJob = scope.launch {
            repository.observeInvite(invite.calleeId).collectLatest { current ->
                if (active?.invite?.callId != invite.callId) return@collectLatest
                when {
                    current == null -> {
                        val ended = active
                        if (ended?.connected != true) notice = "تماس برقرار نشد"
                        active = null
                        timeoutJob?.cancel()
                        if (ended != null) {
                            logEnded(
                                ended,
                                if (ended.connected) Message.CALL_ANSWERED else Message.CALL_NO_ANSWER
                            )
                        }
                    }
                    current.status == CallInvite.STATUS_ACTIVE -> {
                        timeoutJob?.cancel()
                        if (active?.connected != true) connectedAt = System.currentTimeMillis()
                        active = active?.copy(connected = true)
                    }
                    current.status == CallInvite.STATUS_DECLINED -> {
                        notice = "تماس رد شد"
                        val ended = active
                        active = null
                        timeoutJob?.cancel()
                        if (ended != null) logEnded(ended, Message.CALL_DECLINED)
                        repository.clear(invite.calleeId)
                    }
                }
            }
        }
    }

    /** اگر طرف مقابل تا [RING_TIMEOUT_MS] جواب نداد، زنگ خودش قطع می‌شود. */
    private fun startTimeout(invite: CallInvite) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(RING_TIMEOUT_MS)
            if (active?.invite?.callId == invite.callId && active?.connected != true) {
                notice = "پاسخی داده نشد"
                val ended = active
                active = null
                if (ended != null) logEnded(ended, Message.CALL_NO_ANSWER)
                repository.clear(invite.calleeId)
            }
        }
    }

    private const val RING_TIMEOUT_MS = 45_000L
}

/** تماس در جریان. [mine] یعنی من زنگ زده‌ام. */
data class ActiveCall(
    val invite: CallInvite,
    val mine: Boolean,
    val connected: Boolean
) {
    /** نام طرف مقابل، از دید من. */
    val peerName: String get() = if (mine) invite.calleeName else invite.callerName
}
