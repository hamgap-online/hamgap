package online.hamgap.app.ui.update

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.data.AppRelease
import online.hamgap.app.data.UpdateRepository
import online.hamgap.app.util.ApkInstaller
import online.hamgap.app.util.readDismissedUpdate
import online.hamgap.app.util.writeDismissedUpdate

/**
 * وضعیت به‌روزرسانی برای کارت داخل اپ و ردیف تنظیمات.
 *
 * بررسی نسخه یک‌بار در هر اجرا انجام می‌شود و اگر شبکه نبود، بی‌صدا رد می‌شود؛ اپ هیچ‌وقت
 * به‌خاطر آپدیتر کند یا خطاکار نمی‌شود.
 */
class UpdateViewModel : ViewModel() {

    private val _release = MutableStateFlow<AppRelease?>(null)
    val release: StateFlow<AppRelease?> = _release.asStateFlow()

    private val _mandatory = MutableStateFlow(false)
    val mandatory: StateFlow<Boolean> = _mandatory.asStateFlow()

    private val _dismissed = MutableStateFlow(false)
    val dismissed: StateFlow<Boolean> = _dismissed.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** ۰ تا ۱۰۰ هنگام دانلود، ۱- وقتی دانلودی در جریان نیست. */
    private val _progress = MutableStateFlow(-1)
    val progress: StateFlow<Int> = _progress.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var checked = false
    private var downloading = false

    fun check(context: Context, force: Boolean = false) {
        if (checked && !force) return
        checked = true
        val app = context.applicationContext
        viewModelScope.launch {
            _checking.value = true
            UpdateRepository.latest().onSuccess { latest ->
                val current = currentVersionCode(app)
                if (latest.versionCode > current) {
                    _release.value = latest
                    _mandatory.value = UpdateRepository.isMandatory(latest, current)
                    _dismissed.value = readDismissedUpdate(app) == latest.versionCode
                } else {
                    _release.value = null
                    _mandatory.value = false
                    _dismissed.value = false
                }
            }
            _checking.value = false
        }
    }

    fun dismiss(context: Context) {
        val version = _release.value?.versionCode ?: return
        writeDismissedUpdate(context.applicationContext, version)
        _dismissed.value = true
    }

    fun update(context: Context) {
        val latest = _release.value ?: return
        if (downloading) return
        val app = context.applicationContext
        if (!ApkInstaller.canInstall(app)) {
            _message.value = app.getString(R.string.update_permission_needed)
            ApkInstaller.openInstallPermission(app)
            return
        }
        downloading = true
        viewModelScope.launch {
            _progress.value = 0
            ApkInstaller.download(app, latest) { percent -> _progress.value = percent }
                .onSuccess { file ->
                    _progress.value = 100
                    ApkInstaller.install(app, file)
                        .onFailure { _message.value = app.getString(R.string.update_failed) }
                }
                .onFailure { _message.value = app.getString(R.string.update_failed) }
            downloading = false
            _progress.value = -1
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun currentVersionCode(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }.getOrDefault(0)
}
