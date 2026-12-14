package online.hamgap.app.ui.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.DriveUploader
import online.hamgap.app.data.UserProfile
import online.hamgap.app.util.ImageCompressor

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel : ViewModel() {
    private val userRepository = ServiceLocator.userRepository
    private val authRepository = ServiceLocator.authRepository

    val profile: StateFlow<UserProfile?> = authRepository.authState
        .flatMapLatest { uid -> if (uid == null) flowOf(null) else userRepository.observeProfile(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** شماره برای حساب‌های شماره‌ای، ایمیل برای بقیه. */
    val contact: String get() = authRepository.currentContact

    /** حساب‌های شماره‌ای رمز عبور ندارند، پس گزینه تغییر رمز برایشان معنا ندارد. */
    val isPhoneAccount: Boolean get() = authRepository.isPhoneAccount

    init {
        // Accounts created before usernames existed get their @handle the first time the
        // profile is opened, so the row is never missing.
        var asked = false
        viewModelScope.launch {
            profile.collect { current ->
                if (!asked && current != null && current.username.isBlank()) {
                    asked = true
                    authRepository.ensureProfile()
                }
            }
        }
    }

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _uploadingPhoto = MutableStateFlow(false)
    val uploadingPhoto: StateFlow<Boolean> = _uploadingPhoto.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun saveName(raw: String, onSaved: () -> Unit) {
        val name = raw.trim()
        if (name.isBlank()) {
            _error.value = ERROR_EMPTY
            return
        }
        viewModelScope.launch {
            _saving.value = true
            _error.value = null
            val result = authRepository.updateDisplayName(name)
            _saving.value = false
            if (result.isSuccess) {
                authRepository.currentUid?.let { ServiceLocator.chatRepository.updateCachedName(it, name) }
                onSaved()
            } else {
                _error.value = result.exceptionOrNull()?.message ?: ERROR_GENERIC
            }
        }
    }

    fun changePhoto(context: Context, uri: Uri) {
        if (_uploadingPhoto.value) return
        viewModelScope.launch {
            _uploadingPhoto.value = true
            try {
                val image = withContext(Dispatchers.IO) {
                    ImageCompressor.compress(context, uri, maxDimension = 512, maxBytes = 90 * 1024)
                }
                if (image == null) {
                    _message.value = "عکس خوانده نشد، یکی دیگر انتخاب کن"
                    return@launch
                }
                val name = "avatar-" + System.currentTimeMillis() + ".jpg"
                val uploaded = withContext(Dispatchers.IO) {
                    DriveUploader.upload(image.bytes, name, "image/jpeg")
                }.getOrElse {
                    _message.value = it.message ?: ERROR_GENERIC
                    return@launch
                }
                val url = uploaded.imageUrl ?: uploaded.url
                userRepository.setPhotoUrl(url)
                    .onFailure { _message.value = it.message ?: ERROR_GENERIC }
            } finally {
                _uploadingPhoto.value = false
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun clearMessage() {
        _message.value = null
    }

    private companion object {
        const val ERROR_EMPTY = "نام نمایشی نمی‌تواند خالی باشد"
        const val ERROR_GENERIC = "ذخیره نشد، دوباره تلاش کن"
    }
}
