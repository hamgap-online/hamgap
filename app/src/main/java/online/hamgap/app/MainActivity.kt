package online.hamgap.app

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import online.hamgap.app.data.OutboxSender
import online.hamgap.app.ui.HamgapRoot
import online.hamgap.app.ui.theme.HamgapTheme
import online.hamgap.app.ui.theme.LocalThemeMode
import online.hamgap.app.ui.theme.LocalThemeModeSetter
import online.hamgap.app.ui.theme.ThemeMode
import online.hamgap.app.ui.theme.readThemeMode
import online.hamgap.app.ui.theme.writeThemeMode
import online.hamgap.app.util.VoicePlayer
import online.hamgap.app.util.readHideLastSeen

class MainActivity : ComponentActivity() {

    private var outboxNetworkCallback: ConnectivityManager.NetworkCallback? = null

    /** اینترنت که برگشت، صف ارسال دوباره راه می‌افتد. */
    private fun watchNetworkForOutbox() {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lifecycleScope.launch { OutboxSender.sendAll(applicationContext) }
            }
        }
        outboxNetworkCallback = callback
        runCatching { manager.registerDefaultNetworkCallback(callback) }
    }

    override fun onDestroy() {
        outboxNetworkCallback?.let { callback ->
            val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { manager?.unregisterNetworkCallback(callback) }
        }
        outboxNetworkCallback = null
        super.onDestroy()
    }

    /** میانبر گروه روی صفحه‌ی اصلی: شناسه‌ی گروه را برای ناوبری نگه می‌دارد. */
    private fun rememberShortcutTarget(intent: Intent?) {
        intent?.getStringExtra(EXTRA_CHAT_ID)?.takeIf { it.isNotBlank() }?.let {
            PendingOpen.chatId.value = it
            intent.removeExtra(EXTRA_CHAT_ID)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        rememberShortcutTarget(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rememberShortcutTarget(intent)
        // صف ارسال و بقیه‌ی بخش‌هایی که به حافظه‌ی اپ نیاز دارند.
        ServiceLocator.init(this)
        // پیوست‌هایی که دفعه‌ی قبل نرفتند، همین حالا و با برگشتن اینترنت می‌روند؛
        // حتی اگر کاربر داخل آن چت نباشد.
        lifecycleScope.launch { OutboxSender.sendAll(this@MainActivity) }
        watchNetworkForOutbox()
        // کش پیام‌های صوتی: هر ویس یک‌بار دانلود و روی گوشی نگه داشته می‌شود.
        VoicePlayer.init(this)

        // Presence heartbeat: "online" is a lastSeen stamp younger than three minutes, refreshed
        // every two minutes while the app is on screen.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    ServiceLocator.userRepository.touchLastSeen(readHideLastSeen(this@MainActivity))
                    delay(HEARTBEAT_MS)
                }
            }
        }

        setContent {
            var mode by remember { mutableStateOf(readThemeMode(this)) }
            val darkTheme = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val setMode: (ThemeMode) -> Unit = { newMode ->
                writeThemeMode(this, newMode)
                mode = newMode
            }

            DisposableEffect(darkTheme) {
                // Both bars stay transparent so the app background runs edge to edge:
                // no tinted strip under the system buttons. Android 8+ can draw dark
                // navigation icons on a light background; older versions cannot, so
                // they keep a dark scrim to stay readable.
                val navScrim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    AndroidColor.TRANSPARENT
                } else {
                    AndroidColor.argb(0x80, 0x00, 0x00, 0x00)
                }
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(navScrim, navScrim) { darkTheme }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Stops Android from painting its own translucent scrim behind the buttons.
                    window.isNavigationBarContrastEnforced = false
                    window.isStatusBarContrastEnforced = false
                }
                onDispose { }
            }

            // The phone's "font size" accessibility setting multiplies every sp value, so the
            // same build looks bigger on one device and smaller on another. The design is tuned
            // for one fixed scale, so the app ignores the system font scale and always renders
            // at 1x: every phone shows exactly the same sizes.
            val systemDensity = LocalDensity.current
            val fixedDensity = remember(systemDensity.density) {
                Density(density = systemDensity.density, fontScale = 1f)
            }

            HamgapTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(
                    LocalDensity provides fixedDensity,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalThemeMode provides mode,
                    LocalThemeModeSetter provides setMode
                ) {
                    HamgapRoot()
                }
            }
        }
    }

    companion object {
        private const val HEARTBEAT_MS = 120_000L

        /** شناسه‌ی گروهی که میانبر صفحه‌ی اصلی باید باز کند. */
        const val EXTRA_CHAT_ID = "online.hamgap.app.extra.CHAT_ID"
    }
}

/** گروهی که با میانبر باید باز شود؛ [online.hamgap.app.ui.HamgapRoot] آن را مصرف می‌کند. */
object PendingOpen {
    val chatId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}
