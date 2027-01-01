package online.hamgap.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.OtpApi

/**
 * ورود با شماره موبایل در دو قدم: فرستادن کد واتساپ، بعد بررسی آن. بعد از تأیید کد،
 * نشست Firebase ساخته می‌شود و AuthGateViewModel خودش کاربر را به مرحله بعد می‌برد،
 * پس این صفحه لازم نیست جایی را باز کند.
 */
class PhoneLoginViewModel : ViewModel() {
    private val authRepository = ServiceLocator.authRepository

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _info = MutableStateFlow<String?>(null)
    val info: StateFlow<String?> = _info.asStateFlow()

    /** True once a code went out, so the screen asks for it. */
    private val _codeStep = MutableStateFlow(false)
    val codeStep: StateFlow<Boolean> = _codeStep.asStateFlow()

    /** Seconds left before another code can be sent. Zero means the button works. */
    private val _wait = MutableStateFlow(0)
    val wait: StateFlow<Int> = _wait.asStateFlow()

    /**
     * هر بار که سرور کد را نادرست می‌داند یکی زیاد می‌شود. صفحه با دیدن تغییرش خانه‌های
     * کد را خالی می‌کند تا کاربر مجبور نباشد شش رقم اشتباه را یکی‌یکی پاک کند.
     */
    private val _codeRejected = MutableStateFlow(0)
    val codeRejected: StateFlow<Int> = _codeRejected.asStateFlow()

    private var timer: Job? = null
    private var phone: String = ""

    fun clearMessages() {
        _error.value = null
        _info.value = null
    }

    /**
     * Clears the whole form. The page calls this whenever it opens from scratch, for example
     * right after signing out: the ViewModel outlives the page, so without it the last session
     * left the code step on screen with a button still waiting for an answer, which looked
     * exactly like the app had frozen.
     */
    fun reset() {
        timer?.cancel()
        timer = null
        phone = ""
        _busy.value = false
        _error.value = null
        _info.value = null
        _codeStep.value = false
        _wait.value = 0
    }

    /** Back to the number field, so a typo can be fixed without leaving the page. */
    fun backToNumber() {
        timer?.cancel()
        _wait.value = 0
        _codeStep.value = false
        phone = ""
        clearMessages()
    }

    /**
     * شماره را پیش از باز شدن کارت «روش دریافت کد» بررسی می‌کند؛ null یعنی درست است.
     */
    fun phoneProblem(countryCode: String, number: String): String? {
        val full = OtpApi.normalizePhone(countryCode + number)
        return if (OtpApi.looksLikePhone(full)) null
        else "شماره موبایل را با کد کشور و فقط با رقم بنویس"
    }

    /** Joins the country code and the number, then asks for a code. */
    fun sendCode(countryCode: String, number: String) {
        if (_busy.value) return
        clearMessages()
        val problem = phoneProblem(countryCode, number)
        if (problem != null) {
            _error.value = problem
            return
        }
        val full = OtpApi.normalizePhone(countryCode + number)
        phone = full
        viewModelScope.launch {
            _busy.value = true
            val result = OtpApi.send(full)
            _busy.value = false
            result.fold(
                onSuccess = {
                    _codeStep.value = true
                    _info.value = "کد را در واتساپ فرستادیم"
                    startWait(60)
                },
                onFailure = { _error.value = online.hamgap.app.data.Errors.friendly(it, "ارسال کد ناموفق بود") }
            )
        }
    }

    /** Checks the code and, when it is right, signs the number in. */
    fun verify(code: String) {
        if (_busy.value) return
        clearMessages()
        val digits = code.filter { it in '0'..'9' }
        if (digits.length != 6) {
            _error.value = "کد ۶ رقمی است"
            return
        }
        if (phone.isBlank()) {
            _codeStep.value = false
            _error.value = "اول شماره را وارد کن"
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val checked = OtpApi.verify(phone, digits)
            if (checked.isFailure) {
                _busy.value = false
                val problem = checked.exceptionOrNull()
                _error.value = online.hamgap.app.data.Errors.friendly(problem, "کد تأیید نشد")
                if (problem is OtpApi.WrongCodeException) _codeRejected.value += 1
                return@launch
            }
            val signedIn = authRepository.signInWithPhone(phone)
            if (signedIn.isFailure) {
                _busy.value = false
                _error.value = online.hamgap.app.data.Errors.friendly(signedIn.exceptionOrNull(), "ورود ناموفق بود")
                return@launch
            }
            // Kept busy on purpose: the gate swaps this page for the next one.
        }
    }

    private fun startWait(seconds: Int) {
        timer?.cancel()
        timer = viewModelScope.launch {
            var left = seconds
            _wait.value = left
            while (left > 0) {
                delay(1_000)
                left -= 1
                _wait.value = left
            }
        }
    }

    override fun onCleared() {
        timer?.cancel()
        super.onCleared()
    }
}
