package online.hamgap.app.ui.groups

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ChatInfo
import online.hamgap.app.data.ChatLinks
import online.hamgap.app.data.DriveUploader
import online.hamgap.app.data.Errors
import online.hamgap.app.data.UserProfile
import online.hamgap.app.util.ImageCompressor

/** یک عضو در فهرست اعضای گروه یا کانال. */
data class MemberRow(
    val profile: UserProfile,
    val isOwner: Boolean,
    val isAdmin: Boolean,
    val isMe: Boolean
)

/**
 * وضعیت صفحه‌ی اطلاعات و ویرایش گروه یا کانال.
 *
 * هر دو صفحه یک ویومدل دارند تا بعد از هر تغییر، چه در صفحه‌ی اطلاعات و چه در
 * ویرایش، همان سند زنده بماند و دوباره خوانده نشود.
 */
class GroupViewModel(private val chatId: String) : ViewModel() {
    private val chatRepository = ServiceLocator.chatRepository
    private val userRepository = ServiceLocator.userRepository
    private val myUid: String = chatRepository.currentUid().orEmpty()

    val chat: StateFlow<ChatInfo?> = chatRepository.observeChatInfo(chatId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** اعضا با نام و عکس تازه؛ اول سازنده، بعد مدیرها، بعد بقیه به ترتیب نام. */
    val members: StateFlow<List<MemberRow>> = combine(chat, userRepository.profiles) { info, profiles ->
        if (info == null) emptyList() else info.memberIds.map { uid ->
            MemberRow(
                profile = profiles[uid] ?: UserProfile(uid = uid, displayName = ""),
                isOwner = uid == info.ownerId,
                isAdmin = uid in info.adminIds,
                isMe = uid == myUid
            )
        }.sortedWith(
            compareByDescending<MemberRow> { it.isOwner }
                .thenByDescending { it.isAdmin }
                .thenBy { it.profile.displayName.lowercase() }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** سازنده یا مدیر: نام و توضیح را عوض می‌کند و عضو اضافه می‌کند. */
    val canManage: StateFlow<Boolean> = chat.combine(MutableStateFlow(myUid)) { info, me ->
        info != null && (me == info.ownerId || me in info.adminIds)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** فقط سازنده: مدیر تعیین می‌کند، عضو بیرون می‌اندازد و گروه را حذف می‌کند. */
    val isOwner: StateFlow<Boolean> = chat.combine(MutableStateFlow(myUid)) { info, me ->
        info != null && me == info.ownerId
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // ---- فرم ویرایش ----
    private val _title = MutableStateFlow<String?>(null)
    private val _about = MutableStateFlow<String?>(null)
    private val _link = MutableStateFlow<String?>(null)

    /** نامی که در فیلد است؛ تا کاربر چیزی ننوشته همان نام فعلی گروه. */
    val title: StateFlow<String> = combine(chat, _title) { info, typed -> typed ?: info?.title.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val about: StateFlow<String> = combine(chat, _about) { info, typed -> typed ?: info?.description.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** لینک عمومی؛ در گروه و کانال. */
    val link: StateFlow<String> = combine(chat, _link) { info, typed -> typed ?: info?.link.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private val _uploadingPhoto = MutableStateFlow(false)
    val uploadingPhoto: StateFlow<Boolean> = _uploadingPhoto.asStateFlow()

    /** برای فعال شدن «ذخیره»: چیزی عوض شده و نام خالی نیست. */
    val dirty: StateFlow<Boolean> = combine(chat, _title, _about, _link) { info, t, a, l ->
        info != null &&
            ((t != null && t.trim() != info.title) ||
                (a != null && a.trim() != info.description) ||
                (l != null && l != info.link)) &&
            (t == null || t.isNotBlank())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** وقتی true شد صفحه بسته می‌شود (ذخیره شد، ترک شد یا حذف شد). */
    private val _finished = MutableStateFlow(false)
    val finished: StateFlow<Boolean> = _finished.asStateFlow()

    /** پس از ترک یا حذف، تا صفحه‌ی گفت‌وگو هم بسته شود نه فقط صفحه‌ی اطلاعات. */
    private val _gone = MutableStateFlow(false)
    val gone: StateFlow<Boolean> = _gone.asStateFlow()

    init {
        viewModelScope.launch {
            chat.collect { info -> info?.memberIds?.forEach { userRepository.watch(it) } }
        }
    }

    fun onTitleChange(value: String) = _title.update { value.take(ChatInfoLimits.TITLE) }
    fun onAboutChange(value: String) = _about.update { value.take(ChatInfoLimits.ABOUT) }
    fun onLinkChange(value: String) = _link.update { ChatLinks.normalize(value).take(ChatInfoLimits.LINK) }

    /** عکس گروه یا کانال را از گالری می‌گیرد، کوچک می‌کند و در فضای فایل می‌گذارد. */
    fun changePhoto(context: Context, uri: Uri) {
        if (_uploadingPhoto.value) return
        viewModelScope.launch {
            _uploadingPhoto.value = true
            try {
                val image = withContext(Dispatchers.IO) {
                    ImageCompressor.compress(context, uri, maxDimension = 512, maxBytes = 120 * 1024)
                }
                if (image == null) {
                    _error.value = "عکس خوانده نشد، یکی دیگر انتخاب کن"
                    return@launch
                }
                val name = "chat-" + chatId + "-" + System.currentTimeMillis() + ".jpg"
                val uploaded = withContext(Dispatchers.IO) {
                    DriveUploader.upload(image.bytes, name, "image/jpeg")
                }.getOrElse {
                    _error.value = it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it)
                    return@launch
                }
                val url = uploaded.imageUrl ?: uploaded.url
                chatRepository.updateChatPhoto(chatId, url).onFailure {
                    _error.value = it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it)
                }
            } finally {
                _uploadingPhoto.value = false
            }
        }
    }

    fun removePhoto() = run({ chatRepository.updateChatPhoto(chatId, null) })

    private fun run(block: suspend () -> Result<Unit>, onDone: () -> Unit = {}) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            block().fold(
                onSuccess = { onDone() },
                onFailure = { _error.value = it.message?.takeIf { m -> m.isNotBlank() } ?: Errors.firestore(it) }
            )
            _busy.value = false
        }
    }

    fun saveDetails() = run(
        block = {
            runCatching {
                chatRepository.updateChatDetails(chatId, title.value, about.value).getOrThrow()
                val typedLink = _link.value
                if (typedLink != null && typedLink != chat.value?.link.orEmpty()) {
                    chatRepository.updateChatLink(chatId, typedLink).getOrThrow()
                }
            }
        },
        onDone = {
            _title.value = null
            _about.value = null
            _link.value = null
            _finished.value = true
        }
    )

    fun addMembers(people: List<UserProfile>) =
        run({ chatRepository.addMembers(chatId, people) })

    fun removeMember(uid: String) = run({ chatRepository.removeMember(chatId, uid) })

    fun setAdmin(uid: String, admin: Boolean) = run({ chatRepository.setAdmin(chatId, uid, admin) })

    fun leave() = run({ chatRepository.leaveChat(chatId) }, onDone = { _gone.value = true })

    fun delete() = run({ chatRepository.deleteChat(chatId) }, onDone = { _gone.value = true })

    fun consumeFinished() {
        _finished.value = false
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
        fun factory(chatId: String) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = GroupViewModel(chatId) as T
        }
    }
}

/** سقف طول نام و توضیح؛ همان‌هایی که قوانین Firestore می‌پذیرند. */
object ChatInfoLimits {
    const val TITLE = 120
    const val ABOUT = 500
    const val LINK = 32
}
