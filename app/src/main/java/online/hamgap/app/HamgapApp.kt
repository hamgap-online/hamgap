package online.hamgap.app

import android.app.Application
import online.hamgap.app.notify.Notify

/**
 * اپ از همین‌جا بالا می‌آید، پس OneSignal هم همین‌جا راه می‌افتد: پیش از هر اکتیویتی،
 * تا اعلانی که اپ را باز می‌کند به مقصد درست برسد.
 */
class HamgapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notify.install(this)
    }
}
