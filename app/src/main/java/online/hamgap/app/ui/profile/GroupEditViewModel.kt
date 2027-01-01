package online.hamgap.app.ui.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.DriveUploader
import online.hamgap.app.data.GroupPerms
import online.hamgap.app.util.ImageCompressor

/**
 * صفحه‌ی «ویرایش گروه» (فقط سازنده). تغییرها اول روی همین صفحه می‌مانند و با «ذخیره»
 * یک‌جا نوشته می‌شوند؛ «اختیارات» هم روی همین حالت کار می‌کند تا ذخیره‌ی آن هم یکی باشد.
 */
class GroupEditViewModel(private val chatId: String) : ViewModel() {

    private val chatRepository = ServiceLocator.chatRepository

    val myUid: String? get() = chatRepository.currentUid()

    val group = chatRepository.observeGroup(chatId)

    private val _name = MutableStateFlow<String?>(null)
    val name: StateFlow<String?> = _name.asStateFlow()

    private val _description = MutableStateFlow<String?>(null)
    val description: StateFlow<String?> = _description.asStateFlow()

    /** نام عمومی که صاحب گروه تایپ می‌کند (null یعنی هنوز از گروه پر نشده). */
    private val _handle = MutableStateFlow<String?>(null)
    val handle: StateFlow<String?> = _handle.asStateFlow()

    sealed interface HandleStatus {
        data object None : HandleStatus
        data object Checking : HandleStatus
        data object Free : HandleStatus
        data class Problem(val text: String) : HandleStatus
    }

    private val _handleStatus = MutableStateFlow<HandleStatus>(HandleStatus.None)
    val handleStatus: StateFlow<HandleStatus> = _handleStatus.asStateFlow()
    private var handleJob: Job? = null
    private var savedHandle: String = ""

    private val _perms = MutableStateFlow<GroupPerms?>(null)
    val perms: StateFlow<GroupPerms?> = _perms.asStateFlow()

    /** عکس تازه‌ای که هنوز ذخیره نشده؛ وقتی null است همان عکس فعلی گروه می‌ماند. */
    private val _newPhoto = MutableStateFlow<String?>(null)
    val newPhoto: StateFlow<String?> = _newPhoto.asStateFlow()

    private val _uploading = MutableStateFlow(false)
    val uploading: StateFlow<Boolean> = _uploading.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    private val _closed = MutableStateFlow(false)
    /** گروه حذف شد یا ازش بیرون آمدی؛ صفحه باید تا فهرست گفت‌وگوها برگردد. */
    val closed: StateFlow<Boolean> = _closed.asStateFlow()

    /** اولین باری که گروه می‌رسد، فیلدها را با مقدار فعلی پر می‌کند. */
    fun seed(name: String, description: String, perms: GroupPerms, username: String = "") {
        if (_handle.value == null) {
            _handle.value = username
            savedHandle = username
        }
        if (_name.value == null) _name.value = name
        if (_description.value == null) _description.value = description
        if (_perms.value == null) _perms.value = perms
    }

    fun setName(value: String) { _name.value = value.take(60) }

    fun setDescription(value: String) { _description.value = value.take(255) }

    fun setPerms(value: GroupPerms) { _perms.value = value }

    /** هر بار که حرفی تایپ می‌شود: اول محلی بررسی می‌شود، بعد از مکث کوتاه از سرور پرسیده می‌شود. */
    fun onHandleTyped(raw: String) {
        handleJob?.cancel()
        val value = raw.trim().removePrefix("@").lowercase().take(32)
        _handle.value = value
        if (value.isEmpty() || value == savedHandle) {
            _handleStatus.value = HandleStatus.None
            return
        }
        if (!chatRepository.isValidGroupHandle(value)) {
            _handleStatus.value = if (value.length < 5) HandleStatus.Problem("حداقل ۵ نویسه")
            else HandleStatus.Problem("فقط a–z، ۰–۹ و _ مجاز است")
            return
        }
        _handleStatus.value = HandleStatus.Checking
        handleJob = viewModelScope.launch {
            delay(450)
            chatRepository.isGroupHandleFree(value, chatId).fold(
                onSuccess = { free ->
                    _handleStatus.value = if (free) HandleStatus.Free
                    else HandleStatus.Problem("این لینک قبلاً گرفته شده")
                },
                onFailure = { _handleStatus.value = HandleStatus.Problem("بررسی نشد، دوباره تلاش کن") }
            )
        }
    }

    fun changePhoto(context: Context, uri: Uri) {
        if (_uploading.value) return
        viewModelScope.launch {
            _uploading.value = true
            try {
                val image = withContext(Dispatchers.IO) {
                    ImageCompressor.compress(context, uri, maxDimension = 512, maxBytes = 90 * 1024)
                }
                if (image == null) {
                    _message.value = "عکس خوانده نشد، یکی دیگر انتخاب کن"
                    return@launch
                }
                val fileName = "group-" + System.currentTimeMillis() + ".jpg"
                val uploaded = withContext(Dispatchers.IO) {
                    DriveUploader.upload(image.bytes, fileName, "image/jpeg")
                }.getOrElse {
                    _message.value = online.hamgap.app.data.Errors.friendly(it, ERROR_GENERIC)
                    return@launch
                }
                _newPhoto.value = uploaded.imageUrl ?: uploaded.url
            } finally {
                _uploading.value = false
            }
        }
    }

    fun save() {
        if (_saving.value || _uploading.value) return
        val currentName = _name.value.orEmpty()
        if (currentName.isBlank()) {
            _message.value = "نام گروه را بنویس"
            return
        }
        val wantedHandle = _handle.value.orEmpty()
        if (wantedHandle != savedHandle) {
            val bad = wantedHandle.isNotEmpty() &&
                (_handleStatus.value is HandleStatus.Problem || _handleStatus.value is HandleStatus.Checking ||
                    !chatRepository.isValidGroupHandle(wantedHandle))
            if (bad) {
                _message.value = "لینک عمومی را درست کن یا خالی بگذار"
                return
            }
        }
        viewModelScope.launch {
            _saving.value = true
            if (wantedHandle != savedHandle) {
                val failure = chatRepository.setGroupHandle(chatId, wantedHandle).exceptionOrNull()
                if (failure != null) {
                    _message.value = online.hamgap.app.data.Errors.friendly(failure, ERROR_GENERIC)
                    _saving.value = false
                    return@launch
                }
                savedHandle = wantedHandle
            }
            chatRepository.updateGroup(
                chatId = chatId,
                name = currentName,
                description = _description.value.orEmpty(),
                perms = _perms.value ?: GroupPerms(),
                photoUrl = _newPhoto.value
            ).fold(
                onSuccess = { _done.value = true },
                onFailure = { _message.value = online.hamgap.app.data.Errors.friendly(it, ERROR_GENERIC) }
            )
            _saving.value = false
        }
    }

    fun deleteGroup() {
        viewModelScope.launch {
            chatRepository.deleteGroup(chatId).fold(
                onSuccess = { _closed.value = true },
                onFailure = { _message.value = online.hamgap.app.data.Errors.friendly(it, ERROR_GENERIC) }
            )
        }
    }

    fun clearMessage() { _message.value = null }

    companion object {
        private const val ERROR_GENERIC = "ذخیره نشد، دوباره تلاش کن"

        fun factory(chatId: String) = viewModelFactory {
            initializer { GroupEditViewModel(chatId) }
        }
    }
}
