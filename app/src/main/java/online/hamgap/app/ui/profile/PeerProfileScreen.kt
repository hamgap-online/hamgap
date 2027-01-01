package online.hamgap.app.ui.profile

import online.hamgap.app.data.Errors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.ServiceLocator
import online.hamgap.app.ui.call.CallController
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.ProfileActionTile
import online.hamgap.app.ui.components.ProfileInfoCard
import online.hamgap.app.ui.components.ProfileInfoEntry
import online.hamgap.app.ui.components.VerifiedName
import online.hamgap.app.util.readPeerMuted
import online.hamgap.app.util.writePeerMuted

/**
 * پروفایل کاربر مقابل، مثل تلگرام: با لمس کارت بالای صفحه‌ی گفت‌وگو باز می‌شود.
 *
 * عکس بزرگ، نام با تیک آبی، وضعیت آنلاین/آخرین بازدید، دکمه‌های «پیام» و «کپی نام
 * کاربری» و یک کارت اطلاعات با نام کاربری و بیو.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeerProfileScreen(
    peerUid: String,
    onBack: () -> Unit = {},
    onMessage: () -> Unit = {},
    viewModel: PeerProfileViewModel = viewModel(
        key = peerUid,
        factory = PeerProfileViewModel.factory(peerUid)
    )
) {
    val peer by viewModel.peer.collectAsStateWithLifecycle()
    val presence by viewModel.presence.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var muted by remember(peerUid) { mutableStateOf(readPeerMuted(context, peerUid)) }

    val muteLabel = stringResource(if (muted) R.string.unmute_chat else R.string.mute_chat)
    val videoNotReady = stringResource(R.string.video_not_ready)
    val callFailed = stringResource(R.string.call_failed)

    // تماس صوتی: اول گفت‌وگوی مستقیم باز (یا ساخته) می‌شود تا سند تماس مجاز باشد،
    // بعد زنگ زده می‌شود. ویدیو فعلاً فعال نیست.
    val startVoiceCall: () -> Unit = {
        val target = peer
        if (target == null) {
            scope.launch { snackbar.showSnackbar(callFailed) }
        } else {
            scope.launch {
                val chatId = ServiceLocator.chatRepository.openDirectChat(target)
                    .getOrElse {
                        snackbar.showSnackbar(Errors.friendly(it, callFailed))
                        return@launch
                    }
                CallController.call(
                    chatId = chatId,
                    peerUid = target.uid,
                    peerName = target.displayName.ifBlank { "کاربر" },
                    myName = ""
                )
            }
        }
    }

    val displayName = peer?.displayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.unknown_user)
    val username = peer?.username.orEmpty()
    val copied = stringResource(R.string.copied)

    fun copyUsername() {
        if (username.isBlank()) return
        clipboard.setText(AnnotatedString("@" + username))
        scope.launch { snackbar.showSnackbar(copied) }
    }

    fun copyName() {
        clipboard.setText(AnnotatedString(displayName))
        scope.launch { snackbar.showSnackbar(copied) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp)
                        .padding(top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(44.dp)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier.size(44.dp)
                        ) {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.more),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            if (username.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.copy_username)) },
                                    onClick = {
                                        menuOpen = false
                                        copyUsername()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.copy_name)) },
                                onClick = {
                                    menuOpen = false
                                    copyName()
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Avatar(
                name = displayName,
                size = 108.dp,
                photoUrl = peer?.photoUrl,
                online = online
            )

            Spacer(Modifier.height(12.dp))
            VerifiedName(
                text = displayName,
                style = MaterialTheme.typography.headlineSmall,
                verified = peer?.verified == true
            )
            if (presence.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = presence,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (online) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(18.dp))

            // چهار دکمه‌ی تلگرامی: پیام، بی‌صدا کردن، تماس و ویدیو.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileActionTile(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = stringResource(R.string.message_action),
                    onClick = onMessage,
                    labelStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                ProfileActionTile(
                    icon = if (muted) Icons.Outlined.NotificationsActive
                    else Icons.Outlined.NotificationsOff,
                    label = muteLabel,
                    onClick = {
                        val next = !muted
                        muted = next
                        writePeerMuted(context, peerUid, next)
                        scope.launch {
                            snackbar.showSnackbar(
                                context.getString(
                                    if (next) R.string.chat_muted else R.string.chat_unmuted
                                )
                            )
                        }
                    },
                    labelStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                ProfileActionTile(
                    icon = Icons.Outlined.Phone,
                    label = stringResource(R.string.call_action),
                    onClick = startVoiceCall,
                    labelStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                ProfileActionTile(
                    icon = Icons.Outlined.Videocam,
                    label = stringResource(R.string.video_action),
                    onClick = { scope.launch { snackbar.showSnackbar(videoNotReady) } },
                    labelStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            if (peer == null) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .size(26.dp),
                    strokeWidth = 2.5.dp
                )
            } else {
                val bio = peer?.bio.orEmpty()
                val usernameLabel = stringResource(R.string.username)
                val bioLabel = stringResource(R.string.bio)
                ProfileInfoCard(
                    rows = buildList {
                        if (username.isNotBlank()) {
                            add(ProfileInfoEntry(value = "@" + username, label = usernameLabel))
                        }
                        if (bio.isNotBlank()) {
                            add(ProfileInfoEntry(value = bio, label = bioLabel))
                        }
                    }
                )
            }
        }
    }
}
