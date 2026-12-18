package online.hamgap.app.ui.profile

import android.content.Intent
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import online.hamgap.app.MainActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.data.UserProfile
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.ProfileActionTile
import online.hamgap.app.ui.components.ProfileInfoCard
import online.hamgap.app.ui.components.ProfileInfoEntry
import online.hamgap.app.ui.components.VerifiedName
import online.hamgap.app.util.lastSeenLabel
import online.hamgap.app.util.readPeerMuted
import online.hamgap.app.util.writePeerMuted

/**
 * اطلاعات گروه، مثل تلگرام: با لمس کارت بالای گفت‌وگوی گروهی باز می‌شود.
 *
 * عکس (حرف اول نام)، نام گروه، شمار اعضا، دکمه‌های «پیام» و «بی‌صدا کردن» و فهرست
 * اعضا با برچسب «مالک» برای سازنده. لمس هر عضو گفت‌وگوی خصوصی با او را باز می‌کند.
 *
 * قلم بالا فقط برای سازنده‌ی گروه دیده می‌شود و صفحه‌ی ویرایش و مدیریت گروه را باز می‌کند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupProfileScreen(
    chatId: String,
    onBack: () -> Unit = {},
    onMessage: () -> Unit = {},
    onEdit: () -> Unit = {},
    onOpenMember: (UserProfile) -> Unit = {},
    onLeft: () -> Unit = {},
    viewModel: GroupProfileViewModel = viewModel(
        key = chatId,
        factory = GroupProfileViewModel.factory(chatId)
    )
) {
    val group by viewModel.group.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val myUid = viewModel.myUid

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var muted by remember(chatId) { mutableStateOf(readPeerMuted(context, chatId)) }

    val muteLabel = stringResource(if (muted) R.string.unmute_chat else R.string.mute_chat)
    val name = group?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat)
    val isOwner = myUid != null && group?.createdBy == myUid
    val members = group?.members.orEmpty()
    val ownerId = group?.createdBy.orEmpty()

    // مالک اول می‌آید، بعد خودم، بعد بقیه به ترتیب نام.
    val sortedMembers = remember(members, profiles, ownerId, myUid) {
        members.map { uid -> profiles[uid] ?: UserProfile(uid = uid) }
            .sortedWith(
                compareBy<UserProfile>(
                    { it.uid != ownerId },
                    { it.uid != myUid },
                    { it.displayName.lowercase() }
                )
            )
    }

    val clipboard = LocalClipboardManager.current
    val leaving by viewModel.leaving.collectAsStateWithLifecycle()
    val left by viewModel.left.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val shownMembers = remember(sortedMembers, query) {
        val needle = query.trim()
        if (needle.isEmpty()) sortedMembers
        else sortedMembers.filter {
            it.displayName.contains(needle, ignoreCase = true) ||
                it.username.contains(needle.removePrefix("@"), ignoreCase = true)
        }
    }
    // سازنده نمی‌تواند برود؛ برای او «ترک کردن» نشان داده نمی‌شود.
    val canLeave = group != null && !isOwner

    // لینک دعوت: عمومی یا خصوصی. خصوصی فقط برای سازنده دیده می‌شود (کد راز است).
    val inviteLink: String? = group?.let { g ->
        when {
            g.username.isNotEmpty() -> "hamgap.online/" + g.username
            g.inviteCode.isNotEmpty() && isOwner -> "hamgap.online/+" + g.inviteCode
            else -> null
        }
    }

    LaunchedEffect(left) { if (left) onLeft() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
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
                    // قلم مدیریت و ویرایش گروه: فقط برای سازنده.
                    if (isOwner) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier.size(44.dp)
                        ) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.edit_group),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    // منوی ⋮ : جستجوی اعضا، افزودن به صفحه اصلی، ترک گروه.
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier.size(44.dp)
                        ) {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.more_options),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.search_members)) },
                                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                    onClick = { menuOpen = false; searching = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.add_to_home)) },
                                    leadingIcon = { Icon(Icons.Outlined.AddBox, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        val ok = pinGroupShortcut(context, chatId, name)
                                        scope.launch {
                                            snackbar.showSnackbar(
                                                context.getString(
                                                    if (ok) R.string.added_to_home_asked
                                                    else R.string.home_shortcut_unsupported
                                                )
                                            )
                                        }
                                    }
                                )
                                if (canLeave) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.leave_group),
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Outlined.ExitToApp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = { menuOpen = false; askLeave = true }
                                    )
                                }
                            }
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
            Avatar(name = name, size = 108.dp, photoUrl = group?.photoUrl)

            Spacer(Modifier.height(12.dp))
            VerifiedName(
                text = name,
                style = MaterialTheme.typography.headlineSmall,
                verified = group?.verified == true,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            if (members.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.members_count, members.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(18.dp))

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
                        writePeerMuted(context, chatId, next)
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
                if (canLeave) {
                    ProfileActionTile(
                        icon = Icons.AutoMirrored.Outlined.ExitToApp,
                        label = stringResource(R.string.leave_action),
                        onClick = { askLeave = true },
                        labelStyle = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val about = group?.description.orEmpty()
            val infoRows = buildList {
                if (about.isNotBlank()) {
                    add(ProfileInfoEntry(value = about, label = stringResource(R.string.description)))
                }
                if (inviteLink != null) {
                    add(ProfileInfoEntry(value = inviteLink, label = stringResource(R.string.invite_link)))
                }
            }
            if (infoRows.isNotEmpty()) {
                // لمس کارت لینک دعوت را کپی می‌کند.
                Box(
                    modifier = Modifier.clickable(enabled = inviteLink != null) {
                        inviteLink?.let {
                            clipboard.setText(AnnotatedString("https://$it"))
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.link_copied)) }
                        }
                    }
                ) {
                    ProfileInfoCard(rows = infoRows)
                }
                Spacer(Modifier.height(14.dp))
            }

            // جستجوی اعضا (از منوی ⋮)
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_members_hint)) },
                    trailingIcon = {
                        IconButton(onClick = { searching = false; query = "" }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
            }

            if (group == null) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .size(26.dp),
                    strokeWidth = 2.5.dp
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        if (shownMembers.isEmpty()) {
                            Text(
                                text = stringResource(R.string.no_member_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                        shownMembers.forEachIndexed { index, member ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                            val isMe = member.uid == myUid
                            MemberRow(
                                member = member,
                                isOwner = member.uid == ownerId,
                                isMe = isMe,
                                // روی خودم ضربه بزنم جایی باز نمی‌شود: به خودم پیام نمی‌دهم.
                                onClick = { if (!isMe) onOpenMember(member) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { if (!leaving) askLeave = false },
            text = { Text(stringResource(R.string.leave_group_confirm)) },
            confirmButton = {
                TextButton(
                    enabled = !leaving,
                    onClick = { askLeave = false; viewModel.leave() }
                ) {
                    Text(stringResource(R.string.leave_group), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { askLeave = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/**
 * میانبر گروه را روی صفحه‌ی اصلی گوشی می‌گذارد (اندروید از کاربر تأیید می‌گیرد).
 * درست‌بودن یعنی درخواست رفت؛ نه اینکه کاربر تأیید کرده باشد.
 */
private fun pinGroupShortcut(context: android.content.Context, chatId: String, label: String): Boolean {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
    val open = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra(MainActivity.EXTRA_CHAT_ID, chatId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    val shortcut = ShortcutInfoCompat.Builder(context, "group_$chatId")
        .setShortLabel(label.take(24))
        .setLongLabel(label)
        .setIcon(IconCompat.createWithResource(context, online.hamgap.app.R.mipmap.ic_launcher))
        .setIntent(open)
        .build()
    return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}

@Composable
private fun MemberRow(
    member: UserProfile,
    isOwner: Boolean,
    isMe: Boolean,
    onClick: () -> Unit
) {
    val name = when {
        member.displayName.isNotBlank() -> member.displayName
        else -> stringResource(R.string.unknown_user)
    }
    val status = lastSeenLabel(member.lastSeen, member.hideLastSeen, member.isOnline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isMe, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            name = name,
            size = 46.dp,
            photoUrl = member.photoUrl,
            online = member.isOnline
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            VerifiedName(
                text = if (isMe) name + " (" + stringResource(R.string.you) + ")" else name,
                style = MaterialTheme.typography.titleSmall,
                verified = member.verified
            )
            if (status.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (member.isOnline) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isOwner) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(R.string.owner),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
