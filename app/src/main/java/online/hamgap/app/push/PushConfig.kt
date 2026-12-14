package online.hamgap.app.push

/**
 * آدرس اسکریپت اعلان (Apps Script) و کلید مشترکش.
 *
 * تا وقتی این دو خالی باشند هیچ پوشی فرستاده نمی‌شود و ارسال و دریافت پیام مثل قبل
 * کار می‌کند؛ پس اپ بدون این تنظیم هم سالم است. راه‌اندازی در
 * `docs/push-notifications.md` نوشته شده است.
 */
object PushConfig {
    /** آدرس /exec اسکریپت اعلان. */
    const val URL = ""

    /** همان کلیدی که در Script Properties با نام PUSH_SECRET گذاشته می‌شود. */
    const val SECRET = ""
}
