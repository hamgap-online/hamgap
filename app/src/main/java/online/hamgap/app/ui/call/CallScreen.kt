package online.hamgap.app.ui.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import online.hamgap.app.data.CallInvite
import online.hamgap.app.ui.components.Avatar

/**
 * صفحه‌ی تماس صوتی.
 *
 * صدای تماس از یک اتاق صوتی می‌آید که داخل یک WebView پنهان اجرا می‌شود؛ خود صفحه‌ی
 * تماس اما کامل مال هم‌گپ است: عکس و نام طرف مقابل، مدت تماس، قطع صدا، بلندگو و
 * دکمه‌ی سرخ. ظاهر اتاق دیده نمی‌شود، فقط صدایش.
 *
 * نام اتاق از سند تماس می‌آید، پس هر دو طرف بدون هیچ سرور اضافه‌ای به یک اتاق می‌رسند.
 * آدرس سرور در [CallServer.HOST] است؛ با عوض کردن آن می‌شود روی سرور خودتان رفت.
 */
@Composable
fun CallScreen(call: ActiveCall, onEnd: () -> Unit) {
    val context = LocalContext.current
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(true) }
    var joined by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }

    // بلندگو پیش‌فرض روشن است تا صدای تماس از همان اول شنیده شود.
    val audio = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    DisposableEffect(speakerOn) {
        runCatching { audio?.isSpeakerphoneOn = speakerOn }
        onDispose { }
    }

    LaunchedEffect(call.connected, joined) {
        if (!call.connected) {
            elapsed = 0L
            return@LaunchedEffect
        }
        while (true) {
            delay(1000)
            elapsed += 1
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B1220), Color(0xFF131C2B), Color(0xFF0B1220))
                )
            )
    ) {
        // اتاق صوتی، پشت همه‌چیز و بی‌صدا از نظر ظاهر: فقط صدا و میکروفونش لازم است.
        CallRoom(
            room = call.invite.room,
            displayName = if (call.mine) call.invite.callerName else call.invite.calleeName,
            onJoined = { joined = true }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Avatar(name = call.peerName, size = 120.dp, photoUrl = null)
            Spacer(Modifier.height(18.dp))
            Text(
                text = call.peerName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = callStatusLabel(call, joined, elapsed),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundCallButton(
                    icon = if (muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    label = if (muted) "صدا وصل شد" else "قطع صدا",
                    active = muted,
                    onClick = { muted = !muted }
                )
                RoundCallButton(
                    icon = Icons.Filled.VolumeUp,
                    label = "بلندگو",
                    active = speakerOn,
                    onClick = { speakerOn = !speakerOn }
                )
            }

            Spacer(Modifier.height(28.dp))

            Surface(
                shape = CircleShape,
                color = Color(0xFFE5484D),
                modifier = Modifier
                    .size(72.dp)
                    .clickableNoRipple(onEnd)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = "پایان تماس",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "پایان تماس",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
    }
}

/** زنگ ورودی: نام زنگ‌زننده و دو دکمه. */
@Composable
fun IncomingCallScreen(invite: CallInvite, onAccept: () -> Unit, onDecline: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B1220), Color(0xFF16233A), Color(0xFF0B1220))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(40.dp))
            Avatar(name = invite.callerName, size = 120.dp, photoUrl = null)
            Spacer(Modifier.height(18.dp))
            Text(
                text = invite.callerName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "تماس صوتی ورودی…",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                RoundCallButton(
                    icon = Icons.Filled.CallEnd,
                    label = "رد کردن",
                    active = false,
                    tint = Color(0xFFE5484D),
                    onClick = onDecline
                )
                RoundCallButton(
                    icon = Icons.Outlined.Phone,
                    label = "پاسخ",
                    active = false,
                    tint = Color(0xFF2EBD6B),
                    onClick = onAccept
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun RoundCallButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
            modifier = Modifier
                .size(64.dp)
                .clickableNoRipple(onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick
)

private fun callStatusLabel(call: ActiveCall, joined: Boolean, elapsed: Long): String = when {
    call.connected && elapsed > 0 -> clock(elapsed)
    call.connected -> "در حال برقراری صدا…"
    call.mine -> if (joined) "در انتظار پاسخ…" else "در حال تماس…"
    else -> "در حال اتصال…"
}

private fun clock(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}

/** اتاق صوتی پنهان؛ فقط میکروفون و پخش صدایش لازم است. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CallRoom(room: String, displayName: String, onJoined: () -> Unit) {
    val context = LocalContext.current

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val askMic = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result -> granted = result }

    LaunchedEffect(Unit) {
        if (!granted) askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    if (!granted) return

    val webView = remember(room) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                databaseEnabled = true
                allowFileAccess = false
                allowContentAccess = false
            }
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    val wantsAudio = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    if (wantsAudio) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                    } else {
                        request.deny()
                    }
                }
            }
            addJavascriptInterface(CallBridge(onJoined), "HamgapCall")
            loadDataWithBaseURL(
                "https://${CallServer.HOST}/",
                callPage(room, displayName),
                "text/html",
                "UTF-8",
                null
            )
        }
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching { webView.stopLoading() }
            runCatching { webView.loadUrl("about:blank") }
            runCatching { webView.destroy() }
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize()
    )
}

private class CallBridge(private val onJoined: () -> Unit) {
    @JavascriptInterface
    fun joined() {
        onJoined()
    }
}

/** آدرس سرور اتاق صوتی. */
object CallServer {
    const val HOST = "meet.jit.si"
}

/**
 * صفحه‌ی کوچکی که اتاق صوتی را می‌سازد.
 *
 * صدا روشن و تصویر خاموش است؛ هیچ نوار ابزاری و پیش‌صفحه‌ای هم نشان داده نمی‌شود،
 * چون رابط کاربری تماس مال خود اپ است.
 */
private fun callPage(room: String, displayName: String): String {
    val safeRoom = room.filter { it.isLetterOrDigit() || it == '_' }
    val safeName = displayName.replace("\\", "").replace("\"", "").replace("<", "").replace(">", "")
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
          <style>html,body,#meet{height:100%;margin:0;background:transparent;}</style>
        </head>
        <body>
          <div id="meet"></div>
          <script src="https://${CallServer.HOST}/external_api.js"></script>
          <script>
            var api = null;
            try {
              api = new JitsiMeetExternalAPI("${CallServer.HOST}", {
                roomName: "$safeRoom",
                parentNode: document.getElementById('meet'),
                userInfo: { displayName: "$safeName" },
                configOverwrite: {
                  startWithAudioMuted: false,
                  startWithVideoMuted: true,
                  startAudioOnly: true,
                  prejoinConfig: { enabled: false },
                  prejoinPageEnabled: false,
                  disableDeepLinking: true,
                  enableWelcomePage: false,
                  requireDisplayName: false,
                  toolbarButtons: [],
                  notifications: [],
                  hideConferenceSubject: true,
                  hideConferenceTimer: true,
                  p2p: { enabled: true }
                },
                interfaceConfigOverwrite: {
                  TOOLBAR_BUTTONS: [],
                  SHOW_JITSI_WATERMARK: false,
                  SHOW_WATERMARK_FOR_GUESTS: false,
                  MOBILE_APP_PROMO: false,
                  DISABLE_JOIN_LEAVE_NOTIFICATIONS: true,
                  DEFAULT_BACKGROUND: "#0B1220"
                }
              });
              api.addListener('videoConferenceJoined', function () {
                try { HamgapCall.joined(); } catch (e) {}
              });
            } catch (e) {}
          </script>
        </body>
        </html>
    """.trimIndent()
}
