package online.hamgap.app.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import androidx.core.content.IntentCompat
import online.hamgap.app.R

/**
 * نتیجه‌ی نصب را از PackageInstaller می‌گیرد. وقتی سیستم منتظر تأیید کاربر است، خودش
 * اینتنت پنجره‌ی تأیید را می‌فرستد و ما همان را باز می‌کنیم.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirm != null) {
                    runCatching {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS ->
                Toast.makeText(context, R.string.update_installed, Toast.LENGTH_LONG).show()

            else ->
                Toast.makeText(context, R.string.update_install_failed, Toast.LENGTH_LONG).show()
        }
    }
}
