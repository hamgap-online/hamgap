package online.hamgap.app.ui.discover

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import online.hamgap.app.R

/**
 * مرورگر داخلی مینی‌اپلیکیشن‌ها.
 *
 * کلیک روی یک مینی‌اپ یا کارت «محبوب‌ترین‌ها» دیگر اپ را به کروم نمی‌فرستد: همان لینک
 * این‌جا تمام‌صفحه و داخل خود هم‌گپ باز می‌شود.
 *
 * صفحه هیچ سربرگی ندارد: نه دکمه‌ی برگشت (کار برگشت را دکمه‌ی سیستمی اندروید و
 * BackHandler انجام می‌دهد) و نه نام سایت. محتوا هم دقیقاً به زیر نوار وضعیت می‌چسبد
 * تا نوار آنتن و شارژ بالای صفحه بماند و سایت از همان‌جا شروع شود. پایین صفحه هم بالای
 * نوار ناوبری گوشی تمام می‌شود تا دکمه‌های سیستم روی محتوای سایت (مثل کادر نوشتن پیام
 * تلگرام) نیفتد.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniAppScreen(
    url: String,
    // نام سایت دیگر بالای صفحه نشان داده نمی‌شود؛ این پارامتر فقط در مسیر ناوبری می‌ماند.
    @Suppress("UNUSED_PARAMETER") title: String = "",
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }

    fun goBackInApp() {
        val view = webView
        if (view != null && view.canGoBack()) view.goBack() else onBack()
    }

    fun reload() {
        failed = false
        webView?.reload()
    }

    BackHandler { goBackInApp() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                // صفحه دقیقاً به زیر نوار وضعیت می‌چسبد: نه سربرگی مانده و نه فاصله‌ی
                // اضافی، پس سایت از همان زیر نوار آنتن و شارژ شروع می‌شود.
                .statusBarsPadding()
                // دکمه‌های ناوبری گوشی و کیبورد نباید روی محتوای صفحه‌ی وب بیفتند:
                // وب‌ویو تا بالای نوار پایین سیستم کوتاه می‌شود و با باز شدن کیبورد
                // هم بالا می‌آید، پس کادر نوشتن پیام (مثل تلگرام) همیشه دیده می‌شود.
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                )
        ) {
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                loadsImagesAutomatically = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                mediaPlaybackRequiresUserGesture = true
                                setSupportZoom(false)
                                builtInZoomControls = false
                                displayZoomControls = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }
                            // بعضی مینی‌اپ‌ها برای ورود به کوکی نیاز دارند.
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): Boolean {
                                    val scheme = request.url.scheme?.lowercase()
                                    if (scheme == "http" || scheme == "https") return false
                                    // tg:، mailto:، tel: و مانند آن‌ها اپ خودشان را می‌خواهند.
                                    return runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                        true
                                    }.getOrDefault(true)
                                }

                                override fun onPageStarted(
                                    view: WebView,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?
                                ) {
                                    failed = false
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    progress = 100
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError
                                ) {
                                    if (request.isForMainFrame) failed = true
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            loadUrl(url)
                            webView = this
                        }
                    },
                    onRelease = { view ->
                        view.stopLoading()
                        view.loadUrl("about:blank")
                        view.destroy()
                        if (webView === view) webView = null
                    }
                )

                if (failed) {
                    FailedCard(
                        url = url,
                        onRetry = ::reload,
                        onOpenBrowser = { openExternalApp(context, url) }
                    )
                }

                // تنها دکمه‌ی باقی‌مانده: نو کردن صفحه. شناور در گوشه‌ی بالا نشسته تا نه
                // جای سایت را تنگ کند و نه بالای صفحه فاصله بسازد.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                        .clickable(onClick = ::reload),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.miniapp_reload),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/** پیام خطای بارگذاری با دو راه خروج: تلاش دوباره یا باز کردن در مرورگر گوشی. */
@Composable
private fun FailedCard(url: String, onRetry: () -> Unit, onOpenBrowser: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.miniapp_failed),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.retry))
                }
                TextButton(onClick = onOpenBrowser) {
                    Text(stringResource(R.string.miniapp_open_browser))
                }
            }
        }
    }
}

/** باز کردن یک لینک در اپ بیرونی؛ برای اسکیم‌هایی که وب‌ویو نمی‌تواند باز کند. */
internal fun openExternalApp(context: android.content.Context, raw: String): Boolean {
    val link = raw.trim()
    if (link.isEmpty()) return false
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
    }.isSuccess
}
