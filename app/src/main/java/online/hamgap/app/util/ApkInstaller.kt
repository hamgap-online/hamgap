package online.hamgap.app.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import online.hamgap.app.data.AppRelease
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * دانلود و نصب نسخه‌ی تازه.
 *
 * نصب کاملاً بی‌صدا ممکن نیست: فایل به PackageInstaller داده می‌شود و خود اندروید یک
 * پنجره‌ی تأیید نشان می‌دهد. کاربر هم یک‌بار باید اجازه‌ی «نصب از منابع ناشناس» را برای
 * هم‌گپ روشن کند.
 */
object ApkInstaller {

    private const val FILE_NAME = "hamgap-update.apk"

    fun canInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** صفحه‌ی اجازه‌ی نصب از منابع ناشناس برای همین اپ. */
    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    suspend fun download(
        context: Context,
        release: AppRelease,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(context.cacheDir, FILE_NAME)
            if (target.exists()) target.delete()
            val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    error("کد پاسخ " + connection.responseCode)
                }
                val total = connection.contentLength.toLong()
                val digest = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                var lastPercent = -1
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            copied += read
                            if (total > 0) {
                                val percent = ((copied * 100) / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                if (release.sha256.isNotBlank()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(release.sha256, ignoreCase = true)) {
                        target.delete()
                        error("هش فایل دانلودشده نمی‌خواند")
                    }
                }
                onProgress(100)
                target
            } finally {
                connection.disconnect()
            }
        }
    }

    /** فایل را به PackageInstaller می‌دهد؛ نتیجه‌اش به [InstallResultReceiver] می‌رسد. */
    fun install(context: Context, apk: File): Result<Unit> = runCatching {
        require(apk.exists() && apk.length() > 0) { "فایل نسخه پیدا نشد" }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            session.openWrite("hamgap.apk", 0, apk.length()).use { output ->
                apk.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
                session.fsync(output)
            }
            val callback = Intent(context, InstallResultReceiver::class.java)
                .setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, sessionId, callback, flags)
            session.commit(pending.intentSender)
        } finally {
            session.close()
        }
    }
}
