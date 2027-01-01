package online.hamgap.app.ui.search

import online.hamgap.app.data.Errors
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator

/**
 * «تنظیمات گروه» پیش از ساخت: گروه عمومی (لینک انتخابی با بررسی زنده) یا خصوصی
 * (لینک دعوت تصادفی). گروه فقط وقتی ساخته می‌شود که ✓ بالای همین صفحه زده شود.
 */
class GroupLinkViewModel : ViewModel() {

    private val chatRepository = ServiceLocator.chatRepository

    sealed interface Status {
        data object None : Status
        data object Checking : Status
        data object Free : Status
        data class Problem(val text: String) : Status
    }

    private val _isPublic = MutableStateFlow(false)
    val isPublic: StateFlow<Boolean> = _isPublic.asStateFlow()

    private val _handle = MutableStateFlow("")
    val handle: StateFlow<String> = _handle.asStateFlow()

    private val _status = MutableStateFlow<Status>(Status.None)
    val status: StateFlow<Status> = _status.asStateFlow()

    /** کد تصادفی پیش‌نمایش لینک خصوصی؛ همین کد هنگام ساخت ثبت می‌شود. */
    val previewCode: String = randomCode()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var checkJob: Job? = null

    fun setPublic(value: Boolean) {
        _isPublic.value = value
        if (value) onHandleTyped(_handle.value) else {
            checkJob?.cancel()
            _status.value = Status.None
        }
    }

    fun onHandleTyped(raw: String) {
        checkJob?.cancel()
        val value = raw.trim().removePrefix("@").lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(32)
        _handle.value = value
        if (value.isEmpty()) {
            _status.value = Status.None
            return
        }
        if (!chatRepository.isValidGroupHandle(value)) {
            _status.value = Status.Problem("حداقل ۵ نویسه از a–z، ۰–۹ و _")
            return
        }
        _status.value = Status.Checking
        checkJob = viewModelScope.launch {
            delay(450)
            // گروه هنوز ساخته نشده؛ شناسه‌ی خالی یعنی «هر نامی که وجود دارد گرفته است».
            chatRepository.isGroupHandleFree(value, "").fold(
                onSuccess = { free ->
                    _status.value = if (free) Status.Free else Status.Problem("این لینک قبلاً گرفته شده")
                },
                onFailure = { _status.value = Status.Problem("بررسی نشد، دوباره تلاش کن") }
            )
        }
    }

    fun clearMessage() { _message.value = null }

    /** گروه را می‌سازد؛ [onCreated] با شناسه‌ی گروه صدا زده می‌شود. */
    fun create(name: String, members: List<String>, onCreated: (String) -> Unit) {
        if (_busy.value) return
        if (_isPublic.value) {
            val s = _status.value
            if (_handle.value.isEmpty() || s !is Status.Free) {
                _message.value = "برای گروه عمومی یک لینک آزاد بنویس"
                return
            }
        }
        _busy.value = true
        viewModelScope.launch {
            chatRepository.createGroupWithLink(
                name = name,
                others = members,
                isPublic = _isPublic.value,
                publicHandle = _handle.value,
                inviteCode = previewCode
            ).fold(
                onSuccess = { created ->
                    created.linkError?.let { _message.value = "گروه ساخته شد، ولی $it" }
                    onCreated(created.chatId)
                },
                onFailure = {
                    _busy.value = false
                    _message.value = Errors.friendly(it, "ساخت گروه شکست خورد")
                }
            )
        }
    }

    private companion object {
        fun randomCode(): String {
            val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
            val random = java.security.SecureRandom()
            return buildString { repeat(22) { append(chars[random.nextInt(chars.length)]) } }
        }
    }
}
