package online.hamgap.app.data

/**
 * آدرس پل Apps Script و کلید مشترکش (`apps-script/Code.gs` و `notify.gs`).
 *
 * یک پل برای دو کار: آپلود فایل روی درایو و فرستادن اعلان با OneSignal. کلید OneSignal
 * فقط در Script properties می‌ماند، نه این‌جا.
 */
object Bridge {
    const val ENDPOINT =
        "https://script.google.com/macros/s/AKfycbz0Ozg3Tue_CMeYAWCd2isCJFsoryj3t0Osb-sTWxg9FR5DA14Oiil1SamWQngrKhvw/exec"

    // Shared secret of the bridge. Rotate it in the script and here together.
    const val SECRET = "HG-7xP9mQ2vL8kR4wN6zT1aB5cY3uF0jD8"

    val isConfigured: Boolean get() = ENDPOINT.startsWith("https://")
}
