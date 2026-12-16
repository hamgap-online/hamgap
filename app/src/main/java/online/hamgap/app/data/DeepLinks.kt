package online.hamgap.app.data

import android.net.Uri

/**
 * لینک گروه و کانال با دامنه‌ی خود هم‌گپ: `hamgap.online/<link>`.
 *
 * دو راه برای رسیدن به اپ هست: طرح اختصاصی `hamgap://chat/<link>` که از هر جایی
 * باز می‌شود، و دامنه‌ی `https://hamgap.online/<link>` که وقتی کاربر روی لینک در
 * مرورگر بزند اپ باز می‌شود. متن لینک در هر دو حالت یکی است تا هر کسی بتواند
 * لینک را برای دیگری بفرستد.
 */
object DeepLinks {
    const val SCHEME = "hamgap"
    const val HOST = "chat"
    const val WEB_HOST = "hamgap.online"

    /** لینکی که کاربر می‌تواند بفرستد؛ همان شکل تلگرام. */
    fun shareUrl(link: String): String = "https://$WEB_HOST/$link"

    /**
     * شناسه‌ی لینک را از آدرس بیرون می‌کشد. هر ورودی نامربوط (مثلاً باز شدن اپ از
     * لانچر) null برمی‌گرداند تا مسیر عادی اپ دست نخورد.
     */
    fun linkFrom(uri: Uri?): String? {
        if (uri == null) return null
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase().orEmpty()
        val fromWeb = scheme == "https" || scheme == "http"
        val isOurWeb = fromWeb && (host == WEB_HOST || host == "www.$WEB_HOST")
        val isOurs = (scheme == SCHEME && (host == HOST || host.isBlank())) || isOurWeb
        if (!isOurs) return null
        val raw = uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter("link")
            ?: return null
        val link = ChatLinks.normalize(raw)
        return link.takeIf { ChatLinks.isValid(it) }
    }
}
