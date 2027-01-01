package online.hamgap.app.ui.chat

import online.hamgap.app.ui.theme.AppIcons
import online.hamgap.app.ui.components.VerifiedName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import online.hamgap.app.util.FileSaver
import online.hamgap.app.util.VoicePlayer
import online.hamgap.app.util.VoiceWave
import online.hamgap.app.util.toPersianDigits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.util.readWallpaper
import online.hamgap.app.util.writeWallpaper
import androidx.activity.compose.BackHandler
import online.hamgap.app.data.Message
import online.hamgap.app.ui.call.CallController
import online.hamgap.app.ui.chat.composer.MessageComposer
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.EmptyState
import online.hamgap.app.ui.theme.LocalChatColors
import online.hamgap.app.util.fileSizeLabel
import online.hamgap.app.util.formatMessageTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: String,
    peerUid: String,
    myName: String = "",
    onBack: () -> Unit,
    onOpenProfile: () -> Unit = {},
    viewModel: ChatViewModel = viewModel(
        key = chatId,
        factory = ChatViewModel.factory(chatId, peerUid)
    )
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val peer by viewModel.peer.collectAsStateWithLifecycle()
    val presence by viewModel.presence.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val uploading by viewModel.uploading.collectAsStateWithLifecycle()

    var viewerUrl by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    var searchQuery by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickWallpaper by remember { mutableStateOf(false) }
    val closeSearch = {
        searchQuery = null
        viewModel.search(null)
    }
    BackHandler(enabled = searchQuery != null) { closeSearch() }
    // ViewModel بعد از چرخش صفحه می‌ماند ولی متن کادر نه؛ هر دو یکی می‌شوند.
    LaunchedEffect(Unit) { viewModel.search(null) }
    var videoUrl by remember { mutableStateOf<String?>(null) }
    // منوی پیام و تأیید حذف: با نگه‌داشتن انگشت روی هر پیام پر می‌شوند.
    var actionRow by remember { mutableStateOf<MsgRow?>(null) }
    var deleteRow by remember { mutableStateOf<MsgRow?>(null) }
    // The composer floats above the messages, so the list needs that much extra room at the
    // bottom to be able to scroll the newest bubble out from under it.
    var composerHeightPx by remember { mutableStateOf(0) }
    val composerHeight = with(LocalDensity.current) { composerHeightPx.toDp() }
    // فاصله‌ی لبه‌ی بالای فیلد پیام تا پایین صفحه، مستقیم از جای واقعی فیلد خوانده می‌شود
    // (نه از جمع ارتفاع کیبورد و نوار ناوبری). با این کار با باز شدن کیبورد، پنل ایموجی یا
    // پیش‌نمایش پیوست، لیست دقیقاً همان‌قدر فضای خالی پایین می‌گیرد که فیلد اشغال کرده است.
    var rootHeightPx by remember { mutableStateOf(0) }
    var composerTopPx by remember { mutableStateOf(0) }
    val composerTopDp = with(LocalDensity.current) { composerTopPx.toDp() }
    val rootHeightDp = with(LocalDensity.current) { rootHeightPx.toDp() }
    val bottomReserveDp = (rootHeightDp - composerTopDp).coerceAtLeast(composerHeight)
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val chatColors = LocalChatColors.current

    // محوشدگی فقط در نوار پایینِ فیلد ورودی: از لبه‌ی پایین صفحه (شامل نوار ناوبری)
    // تا کمی بالاتر از لبه‌ی پایین فیلد، با شروع بسیار ملایم و بدون خط مرزی.
    val navBarBottomPx = with(LocalDensity.current) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
    }
    val composerBottomPadPx = with(LocalDensity.current) { 8.dp.toPx() }
    val fadeSoftLeadPx = with(LocalDensity.current) { 16.dp.toPx() }

    // Read marks are only written while the screen is really in front of the user.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(lifecycleState) {
        viewModel.setVisible(lifecycleState.isAtLeast(Lifecycle.State.RESUMED))
    }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    // reverseLayout: index 0 is the newest message. Follow it when the user is near the bottom
    // or wrote it themselves.
    val newestKey = ui.rows.firstOrNull()?.key
    LaunchedEffect(newestKey) {
        val first = ui.rows.firstOrNull()
        val own = (first as? MsgRow)?.mine == true
        if (first != null && (own || listState.firstVisibleItemIndex <= 2)) {
            listState.animateScrollToItem(0)
        }
    }
    val showJumpDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }

    // با باز شدن کیبورد، اگر کاربر نزدیک آخرین پیام‌هاست، لیست به آخرین پیام برمی‌گردد
    // (مثل تلگرام)؛ اگر بالاتر در تاریخچه می‌خواند، جای او دست نمی‌خورد.
    var stickToNewest by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex <= 3 }.collect { stickToNewest = it }
    }
    LaunchedEffect(bottomReserveDp) {
        if (stickToNewest) listState.scrollToItem(0)
    }

    // پیام‌های صوتی همین گفت‌وگو یک‌بار در پس‌زمینه ذخیره می‌شوند تا پخش بعدی
    // بدون اینترنت و بدون دانلود دوباره کار کند.
    val voiceNotes = remember(ui.rows) {
        ui.rows.filterIsInstance<MsgRow>()
            .filter { it.message.isVoice && !it.message.fileUrl.isNullOrBlank() }
            .map { Triple(it.message.id, it.message.fileUrl.orEmpty(), it.message.fileName) }
            .take(30)
    }
    LaunchedEffect(voiceNotes) { VoicePlayer.prefetch(voiceNotes) }

    val isGroup = viewModel.isGroup
    val group by viewModel.group.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val title = if (isGroup) group?.name ?: stringResource(R.string.chat)
    else peer?.displayName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat)

    // هدر شناور بالای چت، مثل فیلد پیام: با فاصله از لبه‌ی بالای گوشی و محوشدگی ملایم بالای آن.
    val density = LocalDensity.current
    val statusBarTopPx = with(density) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
    }
    val headerMarginTopPx = with(density) { 8.dp.toPx() }
    // ارتفاع کارت میانی اندازه‌گیری می‌شود و همان به دو کارت کنارش داده می‌شود تا هر سه
    // کارت بالای چت دقیقاً هم‌قد باشند (و با بزرگ‌کردن فونت هم چیزی بریده نشود).
    var headerCardHeightPx by remember { mutableStateOf(0) }
    val headerCardHeight =
        if (headerCardHeightPx > 0) with(density) { headerCardHeightPx.toDp() } else 44.dp
    var headerHeightPx by remember { mutableStateOf(0) }
    val headerHeightDp = with(density) { headerHeightPx.toDp() }
    val headerTopSpaceDp = with(density) { statusBarTopPx.toDp() } + 8.dp

    var wallpaper by remember(chatId) { mutableStateOf(readWallpaper(context, chatId)) }

    Scaffold(
        containerColor = chatColors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .onSizeChanged { rootHeightPx = it.height }
        ) {
            ChatWallpaper(wallpaper)
            when {
                ui.error != null -> EmptyState(
                    icon = AppIcons.ErrorOutline,
                    title = stringResource(R.string.error_generic),
                    subtitle = ui.error,
                    isError = true
                )
                ui.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                }
                !ui.hasMessages && !searchQuery.isNullOrBlank() -> EmptyState(
                    icon = AppIcons.ChatBubbleOutline,
                    title = "چیزی پیدا نشد"
                )
                !ui.hasMessages -> EmptyState(
                    icon = AppIcons.ChatBubbleOutline,
                    title = stringResource(R.string.first_message)
                )
                else -> {
                    // Bubbles sit on fixed sides (mine right, theirs left) like Telegram, so the
                    // list is laid out left-to-right; each text picks its own direction.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            // reverseLayout puts this first item at the bottom: messages scroll
                            // behind the floating composer and the newest one can still come out
                            // from under it.
                            item(key = "composer-space") {
                                Spacer(
                                    Modifier.height(
                                        bottomReserveDp + 3.dp
                                    )
                                )
                            }
                            items(ui.rows, key = { it.key }) { row ->
                                when (row) {
                                    is DayRow -> DaySeparator(row.label)
                                    is MsgRow -> MessageBubble(
                                        row = row,
                                        senderName = if (isGroup && !row.mine && row.firstInGroup)
                                            profiles[row.message.senderId]?.displayName else null,
                                        onOpenImage = { viewerUrl = it },
                                        onOpenFile = { url, name ->
                                            FileSaver.start(context, url, name)
                                        },
                                        onOpenVideo = { url -> videoUrl = url },
                                        onLongPress = { row -> actionRow = row },
                                        // ردیف تماس بی‌پاسخ با یک ضربه دوباره زنگ می‌زند.
                                        onRetry = viewModel::retry,
                                        onCallBack = {
                                            CallController.call(
                                                chatId = chatId,
                                                peerUid = peerUid,
                                                peerName = title,
                                                myName = myName
                                            )
                                        }
                                    )
                                }
                            }
                            // فضای خالی بالای لیست تا پیام‌ها از زیر هدر شناور بیرون بمانند.
                            item(key = "header-space") {
                                Spacer(Modifier.height(headerTopSpaceDp + headerHeightDp + 12.dp))
                            }
                        }
                    }
                }
            }

            // محوشدگی بسیار کم و کوتاه: فقط از لبه‌ی بالای گوشی تا لبه‌ی بالای
            // کارت اطلاعات کاربر — همان اندازه و همان نرمیِ نوار پایین صفحه.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val fadeEnd = statusBarTopPx + headerMarginTopPx
                        if (fadeEnd <= 0f) return@drawBehind
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to chatColors.background.copy(alpha = 0.97f),
                                    0.25f to chatColors.background.copy(alpha = 0.82f),
                                    0.55f to chatColors.background.copy(alpha = 0.42f),
                                    1f to Color.Transparent
                                ),
                                startY = 0f,
                                endY = fadeEnd
                            ),
                            topLeft = Offset.Zero,
                            size = Size(size.width, fadeEnd)
                        )
                    }
            )

            // سه کارت شناور و جدا در بالای چت: برگشت، اطلاعات کاربر، تماس و سه‌نقطه.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                if (searchQuery != null) {
                    ChatSearchBar(
                        query = searchQuery.orEmpty(),
                        onQuery = {
                            searchQuery = it
                            viewModel.search(it)
                        },
                        onClose = { closeSearch() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp)
                            .padding(top = 8.dp)
                            .onSizeChanged { headerHeightPx = it.height }
                    )
                } else Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp)
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .onSizeChanged { headerHeightPx = it.height },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // ۱) کارت برگشت
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(headerCardHeight)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                AppIcons.ArrowBackRtl,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }

                    // ۲) کارت اطلاعات کاربر (درازتر، وسط)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onOpenProfile)
                            .onSizeChanged { headerCardHeightPx = it.height }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(
                                name = title,
                                size = 36.dp,
                                photoUrl = if (isGroup) group?.photoUrl else peer?.photoUrl,
                                online = online
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                VerifiedName(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp),
                                    verified = if (isGroup) group?.verified == true
                                    else peer?.verified == true,
                                )
                                if (presence.isNotBlank()) {
                                    Text(
                                        text = presence,
                                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp),
                                        color = if (online) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // ۳) کارت تماس و سه‌نقطه؛ منو از همین کارت بزرگ می‌شود
                    Box(
                        modifier = Modifier.onGloballyPositioned {
                            menuAnchor = Rect(it.positionInWindow(), it.size.toSize())
                        }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier.height(headerCardHeight)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxHeight(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // تماس گروهی فعلاً نیست.
                                if (!isGroup) IconButton(
                                    onClick = {
                                        CallController.call(
                                            chatId = chatId,
                                            peerUid = peerUid,
                                            peerName = title,
                                            myName = myName
                                        )
                                    }
                                ) {
                                    Icon(
                                        AppIcons.Phone,
                                        contentDescription = stringResource(R.string.call_action),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(
                                        AppIcons.MoreVert,
                                        contentDescription = stringResource(R.string.more),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // نوار شیشه‌ای تار از بالای کامپوزر تا پایین صفحه (شامل نوار ناوبری سیستم)
            // که لبه‌ی بالایی‌اش به‌صورت تدریجی محو می‌شود.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        // فقط نوار پایین فیلد: نوار ناوبری + پدینگ پایین کامپوزر + کمی هدایت ملایم
                        val stripHeight = navBarBottomPx + composerBottomPadPx + fadeSoftLeadPx
                        val top = (size.height - stripHeight).coerceAtLeast(0f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.45f to chatColors.background.copy(alpha = 0.42f),
                                    0.75f to chatColors.background.copy(alpha = 0.82f),
                                    1f to chatColors.background.copy(alpha = 0.97f)
                                ),
                                startY = top,
                                endY = size.height
                            ),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, stripHeight)
                        )
                    }
            )

            // imePadding روی پوشش بیرونی است تا ارتفاع اندازه‌گیری‌شده فقط خودِ کامپوزر باشد
            // و باز شدن کیبورد، نوار محو را بی‌دلیل بزرگ نکند.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .onGloballyPositioned { composerTopPx = it.positionInParent().y.toInt() }
            ) {
                // سازنده‌ی گروه همیشه می‌نویسد؛ بقیه‌ی اعضا طبق اختیاراتی که سازنده داده.
                val perms = group?.perms
                val isOwner = group?.createdBy == viewModel.myUid
                val mayText = !isGroup || isOwner || perms?.sendText != false
                val mayMedia = !isGroup || isOwner || perms?.sendMedia != false
                val mediaBlocked = stringResource(R.string.media_blocked)
                if (!mayText) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .onSizeChanged { composerHeightPx = it.height }
                    ) {
                        Text(
                            text = stringResource(R.string.text_blocked),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                        )
                    }
                } else MessageComposer(
                    modifier = Modifier.onSizeChanged { composerHeightPx = it.height },
                    uploading = uploading > 0,
                    onSendText = { viewModel.send(it) },
                    onSendImage = {
                        if (mayMedia) viewModel.sendImage(context.applicationContext, it)
                        else scope.launch { snackbarHostState.showSnackbar(mediaBlocked) }
                    },
                    onSendVideo = {
                        if (mayMedia) viewModel.sendVideo(context.applicationContext, it)
                        else scope.launch { snackbarHostState.showSnackbar(mediaBlocked) }
                    },
                    onSendFile = {
                        if (mayMedia) viewModel.sendAttachment(context.applicationContext, it)
                        else scope.launch { snackbarHostState.showSnackbar(mediaBlocked) }
                    },
                    onSendVoice = {
                        if (mayMedia) viewModel.sendVoice(it)
                        else scope.launch { snackbarHostState.showSnackbar(mediaBlocked) }
                    },
                    onError = { message ->
                        scope.launch { snackbarHostState.showSnackbar(message) }
                    }
                )
            }

            AnimatedVisibility(
                visible = showJumpDown,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = composerHeight + 14.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(AppIcons.KeyboardArrowDown, contentDescription = null)
                }
            }

            // منوی سه‌نقطه: آخرین فرزند، تا روی همه‌ی صفحه و دقیقاً روی کارت تماس/سه‌نقطه بنشیند.
            ChatMenu(
                expanded = menuOpen,
                peerUid = peerUid,
                anchor = menuAnchor,
                onDismiss = { menuOpen = false },
                onVideoCall = {
                    scope.launch {
                        snackbarHostState.showSnackbar("تماس ویدیویی هنوز آماده نیست")
                    }
                },
                onSearch = { searchQuery = "" },
                onWallpaper = { pickWallpaper = true },
                onClear = { confirmClear = true },
                onDelete = { confirmDelete = true }
            )
        }
    }

    if (pickWallpaper) {
        WallpaperDialog(
            onPick = {
                wallpaper = it
                writeWallpaper(context, chatId, it)
                pickWallpaper = false
            },
            onDismiss = { pickWallpaper = false }
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "پاک کردن تاریخچه",
            text = "پیام‌های این گفت‌وگو فقط روی گوشی خودت پنهان می‌شوند.",
            action = "پاک کن",
            onConfirm = {
                confirmClear = false
                viewModel.clearHistory()
            },
            onDismiss = { confirmClear = false }
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "حذف گفت‌وگو",
            text = "گفت‌وگو از فهرست تو حذف می‌شود. طرف مقابل پیام‌ها را همچنان دارد.",
            action = "حذف",
            onConfirm = {
                confirmDelete = false
                viewModel.deleteChat(onBack)
            },
            onDismiss = { confirmDelete = false }
        )
    }

    // منوی پیام: با نگه‌داشتن انگشت روی هر پیام (متن، عکس، ویدیو، ویس یا فایل)
    // گزینه‌ها از پایین باز می‌شوند؛ همان چیزی که در بقیه‌ی پیام‌رسان‌ها هست.
    actionRow?.let { row ->
        val message = row.message
        val link = if (message.isImage) message.imageUrl.orEmpty() else message.fileUrl.orEmpty()
        val name = when {
            message.isFile || message.isVoice ->
                message.fileName.ifBlank { FileSaver.nameFromUrl(link) }
            message.isVideo -> message.fileName.ifBlank { "hamgap-video.mp4" }
            else -> "hamgap-photo.jpg"
        }
        val labelCopy = stringResource(R.string.copy)
        val labelCopyLink = stringResource(R.string.msg_copy_link)
        val labelOpen = stringResource(R.string.msg_open)
        val labelPlay = stringResource(R.string.msg_play)
        val labelSave = stringResource(R.string.msg_save)
        val labelShare = stringResource(R.string.msg_share)
        val labelRemove = stringResource(if (row.mine) R.string.msg_delete else R.string.msg_hide)
        val close = { actionRow = null }

        fun copy(value: String) {
            clipboard.setText(AnnotatedString(value))
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.copied)) }
            close()
        }

        val actions = buildList {
            if (message.text.isNotBlank()) {
                add(MessageAction(labelCopy, AppIcons.ContentCopy) { copy(message.text) })
            }
            if (link.isNotBlank()) {
                when {
                    message.isVideo -> add(
                        MessageAction(labelPlay, AppIcons.PlayArrow) {
                            close()
                            videoUrl = link
                        }
                    )
                    message.isVoice -> add(
                        MessageAction(labelPlay, AppIcons.PlayArrow) {
                            close()
                            VoicePlayer.toggle(message.id, link, message.durationMs, name)
                        }
                    )
                    else -> add(
                        MessageAction(labelOpen, AppIcons.OpenInFull) {
                            close()
                            if (message.isImage) viewerUrl = link
                            else FileSaver.start(context, link, name)
                        }
                    )
                }
                add(
                    MessageAction(labelSave, AppIcons.FileDownload) {
                        close()
                        FileSaver.start(context, link, name)
                    }
                )
                add(
                    MessageAction(labelShare, AppIcons.Share) {
                        close()
                        FileSaver.share(context, link, name)
                    }
                )
                add(MessageAction(labelCopyLink, AppIcons.Link) { copy(link) })
            }
            add(
                MessageAction(
                    label = labelRemove,
                    icon = AppIcons.DeleteOutline,
                    destructive = true
                ) {
                    close()
                    deleteRow = row
                }
            )
        }

        MessageActionSheet(
            preview = messagePreview(message),
            actions = actions,
            onDismiss = close
        )
    }

    deleteRow?.let { row ->
        val mine = row.mine
        AlertDialog(
            onDismissRequest = { deleteRow = null },
            title = {
                Text(stringResource(if (mine) R.string.msg_delete_title else R.string.msg_hide_title))
            },
            text = {
                Text(stringResource(if (mine) R.string.msg_delete_body else R.string.msg_hide_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteRow = null
                        if (mine) viewModel.deleteMessage(row.message.id)
                        else viewModel.hideMessage(row.message.id)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteRow = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    viewerUrl?.let { ImageViewer(url = it, onDismiss = { viewerUrl = null }) }

    // ویدیو داخل خود اپ پخش می‌شود، نه در مرورگر یا اپ دیگر.
    videoUrl?.let { url ->
        VideoPlayerScreen(url = url, onDismiss = { videoUrl = null })
    }

    // دانلود فایل داخل اپ: حلقه‌ی دایره‌ای با درصد، و در پایان «باز کردن» و «پوشه».
    FileSaver.state?.let { download ->
        DownloadDialog(download = download, onClose = { FileSaver.clear() })
    }

    // اشتراک‌گذاری: تا فایل آماده شود همان پنجره‌ی درصد نشان داده می‌شود.
    FileSaver.sharing?.let { download ->
        DownloadDialog(download = download, onClose = { FileSaver.clearSharing() })
    }

    DisposableEffect(Unit) {
        onDispose { VoicePlayer.stop() }
    }
    val playbackError = VoicePlayer.failed
    LaunchedEffect(playbackError) {
        if (playbackError != null) {
            snackbarHostState.showSnackbar(playbackError)
            VoicePlayer.clearFailure()
        }
    }
}

/** سرنوشت پیام در بالای منوی پیام: متنش یا نام نوعش. */
@Composable
private fun messagePreview(message: Message): String = when {
    message.text.isNotBlank() -> message.text
    message.isImage -> stringResource(R.string.photo)
    message.isVideo -> stringResource(R.string.video)
    message.isVoice -> stringResource(R.string.msg_voice)
    message.isFile -> message.fileName.ifBlank { stringResource(R.string.file) }
    else -> stringResource(R.string.chat)
}

@Composable
private fun DaySeparator(label: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    row: MsgRow,
    onOpenImage: (String) -> Unit,
    onOpenFile: (String, String) -> Unit,
    onOpenVideo: (String) -> Unit = {},
    onLongPress: (MsgRow) -> Unit,
    onRetry: (String) -> Unit,
    onCallBack: () -> Unit,
    senderName: String? = null
) {
    val message = row.message
    val colors = LocalChatColors.current
    val mine = row.mine

    // Corners next to the screen edge get small while messages are grouped; only the last
    // message of a group has the "tail".
    val near = 16.dp
    val tight = 5.dp
    val topNear = if (row.firstInGroup) near else tight
    val bottomNear = tight
    val shape = if (mine) {
        RoundedCornerShape(topStart = near, topEnd = topNear, bottomEnd = bottomNear, bottomStart = near)
    } else {
        RoundedCornerShape(topStart = topNear, topEnd = near, bottomEnd = near, bottomStart = bottomNear)
    }

    val bubbleModifier = if (mine) {
        Modifier.clip(shape).background(
            Brush.linearGradient(listOf(colors.bubbleMineStart, colors.bubbleMineEnd))
        )
    } else {
        Modifier.clip(shape).background(colors.bubbleOther)
    }
    val textColor = if (mine) colors.onBubbleMine else colors.onBubbleOther
    val metaColor = textColor.copy(alpha = 0.7f)

    if (message.isCall) {
        CallLogRow(row = row, shape = shape, onCallBack = onCallBack)
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (row.firstInGroup) 6.dp else 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        if (message.isImage) {
            ImageBubble(row, shape, onOpenImage, onRetry, onLongPress = { onLongPress(row) })
        } else if (message.isVideo) {
            VideoBubble(row, shape, onOpenVideo, onRetry, onLongPress = { onLongPress(row) })
        } else if (message.isVoice) {
            VoiceBubble(row, shape, onOpenFile, onRetry, onLongPress = { onLongPress(row) })
        } else if (message.isFile) {
            FileBubble(row, shape, onOpenFile, onRetry, onLongPress = { onLongPress(row) })
        } else {
            Box {
                Column(
                    modifier = bubbleModifier
                        .widthIn(max = 300.dp)
                        .combinedClickable(onClick = {}, onLongClick = { onLongPress(row) })
                        .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    if (!senderName.isNullOrBlank()) {
                        Text(
                            text = senderName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextWithMeta(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            textDirection = TextDirection.Content
                        ),
                        color = textColor
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = message.createdAt.formatMessageTime(),
                                style = MaterialTheme.typography.labelSmall,
                                color = metaColor
                            )
                            if (mine) {
                                Spacer(Modifier.width(3.dp))
                                StatusIcon(row.status, metaColor, colors.tickSeen)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** مثل تلگرام: ساعت کنار آخرین خط می‌نشیند و فقط وقتی جا نباشد به خط بعد می‌رود. */
@Composable
private fun TextWithMeta(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    meta: @Composable () -> Unit
) {
    // در همان مرحله‌ی اندازه‌گیریِ متن پر می‌شود و بلافاصله خوانده می‌شود.
    val holder = androidx.compose.runtime.remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
    androidx.compose.ui.layout.Layout(
        content = {
            Text(text = text, style = style, color = color, onTextLayout = { holder[0] = it })
            meta()
        }
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val info = measurables[1].measure(loose)
        val body = measurables[0].measure(loose)
        val need = info.width + 8.dp.roundToPx()
        val result = holder[0]
        val lines = result?.lineCount ?: 1
        val last = lines - 1
        val rtl = result != null && result.getParagraphDirection(result.getLineStart(last)) ==
            androidx.compose.ui.text.style.ResolvedTextDirection.Rtl
        var width = maxOf(body.width, info.width, constraints.minWidth)
        var height = body.height
        var metaX: Int? = null
        if (lines == 1 && body.width + need <= constraints.maxWidth) {
            width = maxOf(body.width + need, constraints.minWidth)
        } else if (result != null && !rtl && result.getLineRight(last) + need <= constraints.maxWidth) {
            width = maxOf(width, (result.getLineRight(last) + need).toInt())
        } else if (result != null && rtl && lines > 1 && result.getLineLeft(last) >= need) {
            metaX = 0
        } else {
            height += info.height
        }
        layout(width, height) {
            // مختصات فیزیکی: جای متن و ساعت به جهت زبان برنامه وابسته نیست.
            body.place(if (rtl && lines > 1) width - body.width else 0, 0)
            info.place(metaX ?: (width - info.width), height - info.height)
        }
    }
}

/**
 * کارت تماس، مثل واتساپ و هم‌اندازه‌ی کارت ویس.
 *
 * همان حباب گفت‌وگو است (رنگ و گوشه‌های خودش، سمت خودش) با آیکن گوشی و جهت تماس،
 * عنوان و مدت. تماس بی‌پاسخِ ورودی آیکن سرخ و «برای تماس دوباره بزن» می‌گیرد و با
 * یک ضربه دوباره زنگ می‌زند.
 */
@Composable
private fun CallLogRow(row: MsgRow, shape: RoundedCornerShape, onCallBack: () -> Unit) {
    val message = row.message
    val colors = LocalChatColors.current
    val mine = row.mine
    val answered = message.callStatus == Message.CALL_ANSWERED
    val missed = !answered && !mine

    val textColor = if (mine) colors.onBubbleMine else colors.onBubbleOther
    val metaColor = textColor.copy(alpha = 0.7f)
    val accent = if (missed) MaterialTheme.colorScheme.error else textColor

    val title = if (missed) "تماس صوتی بی‌پاسخ" else "تماس صوتی"
    val subtitle = when {
        answered -> callDuration(message.durationMs)
        missed -> "برای تماس دوباره بزن"
        else -> "بی‌پاسخ"
    }
    val icon = when {
        missed -> AppIcons.PhoneMissed
        mine -> AppIcons.CallMade
        else -> AppIcons.CallReceived
    }

    val background = if (mine) {
        Modifier.background(Brush.linearGradient(listOf(colors.bubbleMineStart, colors.bubbleMineEnd)))
    } else {
        Modifier.background(colors.bubbleOther)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (row.firstInGroup) 6.dp else 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .width(250.dp)
                .clip(shape)
                .then(background)
                .clickable(enabled = !answered, onClick = onCallBack)
                .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(textColor.copy(alpha = if (mine) 0.22f else 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 54.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = message.createdAt.formatMessageTime(),
                    style = MaterialTheme.typography.labelSmall,
                    color = metaColor
                )
                if (mine) {
                    Spacer(Modifier.width(4.dp))
                    StatusIcon(row.status, metaColor, colors.tickSeen)
                }
            }
        }
    }
}

/** مدت تماس به شکل کوتاه: «۴۰ ثانیه» یا «۲:۰۵». */
private fun callDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return if (minutes > 0) "%d:%02d".format(minutes, seconds) else "$total ثانیه"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageBubble(
    row: MsgRow,
    shape: RoundedCornerShape,
    onOpenImage: (String) -> Unit,
    onRetry: (String) -> Unit,
    onLongPress: () -> Unit
) {
    val message = row.message
    val colors = LocalChatColors.current
    val ratio = if (message.imageWidth > 0 && message.imageHeight > 0) {
        (message.imageWidth.toFloat() / message.imageHeight).coerceIn(0.6f, 1.6f)
    } else {
        1f
    }
    val url = message.imageUrl.orEmpty()
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context).data(url).crossfade(true).build()
    }
    Box(
        modifier = Modifier
            .width(240.dp)
            .aspectRatio(ratio)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            // عکس در حال ارسال از حافظه‌ی گوشی می‌آید، پس هنوز لینک بازکردن ندارد.
            .combinedClickable(
                enabled = !message.pending,
                onClick = { onOpenImage(url) },
                onLongClick = onLongPress
            )
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message.createdAt.formatMessageTime(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
            if (row.mine) {
                Spacer(Modifier.width(4.dp))
                StatusIcon(row.status, Color.White, colors.tickSeen)
            }
        }
        if (message.pending) {
            // لودر دایره‌ای روی خود عکس؛ اگر ارسال نشد همان دایره تلاش مجدد می‌شود.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center
            ) {
                UploadRing(
                    progress = message.progress,
                    failed = message.failed,
                    onRetry = { onRetry(message.id) },
                    size = 54.dp
                )
            }
        }
    }
}

/** A card for any attachment: icon, real file name, size and the usual time + ticks. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileBubble(
    row: MsgRow,
    shape: RoundedCornerShape,
    onOpen: (String, String) -> Unit,
    onRetry: (String) -> Unit,
    onLongPress: () -> Unit
) {
    val message = row.message
    val colors = LocalChatColors.current
    val mine = row.mine
    val textColor = if (mine) colors.onBubbleMine else colors.onBubbleOther
    val metaColor = textColor.copy(alpha = 0.7f)
    val url = message.fileUrl.orEmpty()

    val background = if (mine) {
        Modifier.background(Brush.linearGradient(listOf(colors.bubbleMineStart, colors.bubbleMineEnd)))
    } else {
        Modifier.background(colors.bubbleOther)
    }

    Row(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .clip(shape)
            .then(background)
            // فایل در حال ارسال هنوز لینکی ندارد؛ باز کردنش کاری نمی‌کند.
            .combinedClickable(
                enabled = !message.pending,
                onClick = { onOpen(url, message.fileName) },
                onLongClick = onLongPress
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(textColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            if (message.pending) {
                // لودر دایره‌ای روی خود کارت فایل؛ شکست = تلاش مجدد با یک ضربه.
                UploadRing(
                    progress = message.progress,
                    failed = message.failed,
                    onRetry = { onRetry(message.id) },
                    tint = textColor,
                    size = 40.dp
                )
            } else {
                Icon(
                    imageVector = AppIcons.InsertDriveFile,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = message.fileName.ifBlank { stringResource(R.string.file) },
                style = MaterialTheme.typography.titleSmall,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = message.fileSize.fileSizeLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = metaColor
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = message.createdAt.formatMessageTime(),
                    style = MaterialTheme.typography.labelSmall,
                    color = metaColor
                )
                if (mine) {
                    Spacer(Modifier.width(4.dp))
                    StatusIcon(row.status, metaColor, colors.tickSeen)
                }
            }
        }
    }
}


/** Telegram-style voice card: round play button, waveform you can tap to seek, time and ticks. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VoiceBubble(
    row: MsgRow,
    shape: RoundedCornerShape,
    onOpenExternal: (String, String) -> Unit,
    onRetry: (String) -> Unit,
    onLongPress: () -> Unit
) {
    val message = row.message
    val colors = LocalChatColors.current
    val mine = row.mine
    val textColor = if (mine) colors.onBubbleMine else colors.onBubbleOther
    val metaColor = textColor.copy(alpha = 0.7f)
    val url = message.fileUrl.orEmpty()
    val id = message.id

    val active = VoicePlayer.isActive(id)
    val isPlaying = active && VoicePlayer.playing
    val isLoading = active && VoicePlayer.loading
    val bars = remember(message.id, message.waveform) {
        if (message.waveform.size >= 8) message.waveform
        else VoiceWave.placeholder(message.id.hashCode().let { kotlin.math.abs(it % 97) })
    }

    var elapsedMs by remember { mutableStateOf(0L) }
    LaunchedEffect(active, isPlaying) {
        if (!active) {
            elapsedMs = 0L
            return@LaunchedEffect
        }
        while (true) {
            elapsedMs = VoicePlayer.tick()
            delay(100)
        }
    }
    val progress = if (active) VoicePlayer.progress else 0f
    val totalMs = message.durationMs
    val label = when {
        active && (isPlaying || elapsedMs > 0) -> elapsedMs.voiceClock()
        totalMs > 0 -> totalMs.voiceClock()
        else -> "۰۰:۰۰"
    }

    val background = if (mine) {
        Modifier.background(Brush.linearGradient(listOf(colors.bubbleMineStart, colors.bubbleMineEnd)))
    } else {
        Modifier.background(colors.bubbleOther)
    }

    Column(
        modifier = Modifier
            .width(250.dp)
            .clip(shape)
            .then(background)
            // نگه‌داشتن انگشت روی کارت ویس، همان منوی پیام را باز می‌کند.
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
            .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(textColor.copy(alpha = if (mine) 0.22f else 0.14f))
                    .clickable(enabled = !message.pending) {
                        if (url.isBlank()) onOpenExternal(url, message.fileName)
                        else VoicePlayer.toggle(id, url, totalMs, message.fileName)
                    },
                contentAlignment = Alignment.Center
            ) {
                if (message.pending) {
                    // ویس در حال ارسال: همان دایره‌ی پخش جای لودر می‌نشیند.
                    UploadRing(
                        progress = message.progress,
                        failed = message.failed,
                        onRetry = { onRetry(message.id) },
                        tint = textColor,
                        size = 40.dp
                    )
                } else if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = textColor
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                WaveBars(
                    bars = bars,
                    progress = progress,
                    playedColor = textColor,
                    idleColor = textColor.copy(alpha = 0.38f),
                    onLongPress = onLongPress,
                    onSeek = { fraction ->
                        if (active) VoicePlayer.seekTo(fraction)
                        else if (url.isNotBlank()) VoicePlayer.toggle(id, url, totalMs, message.fileName)
                    }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 54.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = metaColor
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = message.createdAt.formatMessageTime(),
                style = MaterialTheme.typography.labelSmall,
                color = metaColor
            )
            if (mine) {
                Spacer(Modifier.width(4.dp))
                StatusIcon(row.status, metaColor, colors.tickSeen)
            }
        }
    }
}

/** Bars drawn on a canvas; the played part is filled, a tap or drag moves the position. */
@Composable
private fun WaveBars(
    bars: List<Int>,
    progress: Float,
    playedColor: Color,
    idleColor: Color,
    onLongPress: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val seek by rememberUpdatedState(onSeek)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                    onTap = { offset -> seek((offset.x / size.width).coerceIn(0f, 1f)) }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    seek((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val count = bars.size
        if (count == 0) return@Canvas
        val slot = size.width / count
        val barWidth = (slot * 0.56f).coerceAtLeast(2f)
        val maxHeight = size.height
        bars.forEachIndexed { index, value ->
            val h = (maxHeight * value / 100f).coerceIn(4.dp.toPx(), maxHeight)
            val x = slot * index + (slot - barWidth) / 2f
            val played = (index + 0.5f) / count <= progress
            drawRoundRect(
                color = if (played) playedColor else idleColor,
                topLeft = Offset(x, (maxHeight - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

private fun Long.voiceClock(): String {
    val total = (this / 1000L).coerceAtLeast(0L)
    val text = "%02d:%02d".format(total / 60, total % 60)
    return text.toPersianDigits()
}

/** Opens the Drive link in the browser (or whichever app claims it). */
private fun openLink(context: Context, url: String, onError: () -> Unit) {
    if (url.isBlank()) {
        onError()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure { onError() }
}

/** کارت ویدیو: قاب سیاه با دکمه‌ی پخش؛ با یک ضربه داخل خود اپ پخش می‌شود. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoBubble(
    row: MsgRow,
    shape: RoundedCornerShape,
    onOpen: (String) -> Unit,
    onRetry: (String) -> Unit,
    onLongPress: () -> Unit
) {
    val message = row.message
    val colors = LocalChatColors.current
    val mine = row.mine
    val textColor = if (mine) colors.onBubbleMine else colors.onBubbleOther
    val metaColor = textColor.copy(alpha = 0.7f)
    val url = message.fileUrl.orEmpty()

    Box(
        modifier = Modifier
            .width(240.dp)
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.78f))
            .combinedClickable(
                enabled = !message.pending,
                onClick = { onOpen(url) },
                onLongClick = onLongPress
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message.createdAt.formatMessageTime(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
            if (mine) {
                Spacer(Modifier.width(4.dp))
                StatusIcon(row.status, Color.White, colors.tickSeen)
            }
        }
        if (message.pending) {
            Box(modifier = Modifier.align(Alignment.Center)) {
                UploadRing(
                    progress = message.progress,
                    failed = message.failed,
                    onRetry = { onRetry(message.id) },
                    size = 56.dp
                )
            }
        }
        if (message.pending && !message.failed) {
            // دکمه‌ی پخش وسط کار نمی‌کند تا کاربر با حلقه‌ی ارسال اشتباه نگیرد.
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.25f)))
        }
    }
}

/**
 * پنجره‌ی دانلود فایل: درصد، و در پایان «باز کردن» فایل یا «پوشه»ی دانلودها.
 * فایل روی خود گوشی ذخیره می‌شود، پس دیگر لازم نیست به کروم یا Drive برود.
 */
@Composable
private fun DownloadDialog(download: FileSaver.Download, onClose: () -> Unit) {
    val context = LocalContext.current
    val title = when {
        download.failed -> stringResource(R.string.download_failed)
        download.done -> stringResource(R.string.download_saved)
        else -> stringResource(R.string.downloading)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column {
                Text(
                    text = download.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                when {
                    download.failed -> Text(
                        text = stringResource(R.string.download_failed_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    download.done -> Text(
                        text = download.folder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            progress = { download.progress },
                            modifier = Modifier.size(38.dp),
                            strokeWidth = 3.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(text = "${(download.progress * 100).toInt()}%")
                    }
                }
            }
        },
        confirmButton = {
            when {
                download.done -> TextButton(onClick = {
                    download.uri?.let { FileSaver.open(context, it) }
                    onClose()
                }) { Text(stringResource(R.string.open_file)) }
                download.failed -> TextButton(onClick = onClose) { Text(stringResource(R.string.ok_button)) }
                else -> TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        },
        dismissButton = if (download.done) {
            {
                TextButton(onClick = {
                    FileSaver.openFolder(context)
                    onClose()
                }) { Text(stringResource(R.string.download_folder)) }
            }
        } else null
    )
}

/**
 * حلقه‌ی ارسال: دایره‌ای پر می‌شود تا صد درصد، و اگر ارسال شکست بخورد همان حلقه
 * سرخ می‌شود و آیکن تلاش مجدد می‌گیرد؛ یک ضربه دوباره می‌فرستد.
 */
@Composable
private fun UploadRing(
    progress: Float,
    failed: Boolean,
    onRetry: () -> Unit,
    tint: Color = Color.White,
    size: Dp = 44.dp
) {
    val ringColor = if (failed) Color(0xFFE5484D) else tint
    if (failed) {
        // مثل واتساپ: به‌جای لودینگ، قرصی با آیکن و نوشته‌ی «تلاش مجدد» که با یک ضربه
        // همان فایل را دوباره می‌فرستد.
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = AppIcons.Refresh,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "تلاش مجدد",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.size(size),
                strokeWidth = 3.dp,
                color = ringColor,
                trackColor = Color.White.copy(alpha = 0.25f)
            )
            Text(
                text = (progress * 100).toInt().toString(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

@Composable
private fun StatusIcon(status: DeliveryStatus, color: Color, seenColor: Color) {
    val (icon, tint) = when (status) {
        DeliveryStatus.PENDING -> AppIcons.Schedule to color
        DeliveryStatus.SENT -> AppIcons.Done to color
        DeliveryStatus.SEEN -> AppIcons.DoneAll to seenColor
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(14.dp),
        tint = tint
    )
}
