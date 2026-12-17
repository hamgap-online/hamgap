package online.hamgap.app.ui.groups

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import online.hamgap.app.data.DeepLinks
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R
import online.hamgap.app.data.UserProfile
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.VerifiedName
import online.hamgap.app.util.fa
import online.hamgap.app.util.lastSeenLabel

/**
 * صفحه‌ی اطلاعات گروه یا کانال، شبیه تلگرام: عکس و نام بالا، چند دکمه‌ی سریع،
 * و زیرش فهرست اعضا با نشان «مالک» و «مدیر».
 *
 * سازنده و مدیرها مداد ویرایش و «افزودن اعضا» را می‌بینند. فقط سازنده با نگه‌داشتن
 * انگشت روی یک عضو او را مدیر می‌کند یا بیرون می‌اندازد. ترک کردن برای همه‌ی
 * اعضا هست، جز سازنده که به‌جایش «حذف گروه» دارد.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    chatId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddMembers: () -> Unit,
    /** بعد از ترک یا حذف: تا صفحه‌ی گفت‌وگو هم بسته شود. */
    onGone: () -> Unit,
    viewModel: GroupViewModel = viewModel(key = "group-$chatId", factory = GroupViewModel.factory(chatId))
) {
    val chat by viewModel.chat.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val canManage by viewModel.canManage.collectAsStateWithLifecycle()
    val isOwner by viewModel.isOwner.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // چند نفر همین حالا آنلاین‌اند؛ همان خط «۲٬۹۲۸ عضو، ۱۱۱ آنلاین».
    val onlineCount = members.items.count { it.profile.isOnline }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<MemberRow?>(null) }

    LaunchedEffect(gone) { if (gone) onGone() }
    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }

    val info = chat
    val isChannel = info?.isChannel == true
    val title = info?.title.orEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = {},
                actions = {
                    if (canManage) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        if (info == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            }
            return@Scaffold
        }

        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item(key = "head") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(4.dp))
                    Avatar(name = title, size = 112.dp, photoUrl = info.photoUrl)
                    Spacer(Modifier.height(14.dp))
                    // نام و تیک آبی، وسط‌چین مثل پروفایل گروه در تلگرام.
                    VerifiedName(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        verified = info.verified
                    )
                    Spacer(Modifier.height(4.dp))
                    // «۲٬۹۲۸ عضو، ۱۱۱ آنلاین»: تعداد اعضا از سند و آنلاین‌ها از فهرست اعضا.
                    val membersText = if (isChannel) {
                        stringResource(R.string.channel_subscribers, info.memberIds.size.fa())
                    } else {
                        stringResource(R.string.group_members, info.memberIds.size.fa())
                    }
                    val onlineText = if (onlineCount > 0) {
                        stringResource(R.string.members_online_suffix, onlineCount.fa())
                    } else {
                        ""
                    }
                    Text(
                        text = membersText + onlineText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }

            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // سه دکمه‌ی پروفایل، مثل تلگرام: پیام، افزودن اعضا، ترک کردن.
                    ActionTile(
                        icon = Icons.AutoMirrored.Outlined.ExitToApp,
                        label = stringResource(
                            if (isOwner) R.string.delete_chat_action else R.string.leave_chat_action
                        ),
                        danger = true,
                        modifier = Modifier.weight(1f),
                        onClick = { if (isOwner) confirmDelete = true else confirmLeave = true }
                    )
                    if (canManage) {
                        ActionTile(
                            icon = Icons.Outlined.PersonAdd,
                            label = stringResource(R.string.add_members),
                            modifier = Modifier.weight(1f),
                            onClick = onAddMembers
                        )
                    }
                    ActionTile(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        label = stringResource(R.string.message_action),
                        modifier = Modifier.weight(1f),
                        onClick = onBack
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            // توضیحات و لینک دعوت، دو کارت جدا مثل تلگرام.
            if (info.description.isNotBlank()) {
                item(key = "about") {
                    InfoCard(label = stringResource(R.string.about_label)) {
                        Text(
                            text = info.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (info.link.isNotBlank()) {
                item(key = "link") {
                    InfoCard(label = stringResource(R.string.invite_link_label)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(DeepLinks.shareUrl(info.link)))
                                    scope.launch {
                                        snackbar.showSnackbar(context.getString(R.string.link_copied))
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DeepLinks.shareUrl(info.link),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Outlined.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            item(key = "members-card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column {
                        if (canManage) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onAddMembers)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    text = stringResource(
                                        if (isChannel) R.string.add_subscribers else R.string.add_members
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
            }

            items(members, key = { it.profile.uid }) { row ->
                MemberItem(
                    row = row,
                    // فقط سازنده روی دیگران منو دارد.
                    onClick = { if (isOwner && !row.isMe && !row.isOwner) menuFor = row }
                )
            }
            item(key = "end") { Spacer(Modifier.height(32.dp)) }
        }
    }

    // منوی عضو: مدیر کن / مدیریت را بردار / حذف از گروه.
    menuFor?.let { row ->
        val name = row.profile.displayName.ifBlank { stringResource(R.string.user_default_name) }
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(name) },
            text = {
                Column {
                    DialogAction(
                        icon = Icons.Outlined.AdminPanelSettings,
                        label = stringResource(
                            if (row.isAdmin) R.string.remove_admin else R.string.make_admin
                        )
                    ) {
                        viewModel.setAdmin(row.profile.uid, !row.isAdmin)
                        menuFor = null
                    }
                    DialogAction(
                        icon = Icons.Outlined.PersonRemove,
                        label = stringResource(R.string.remove_from_chat),
                        danger = true
                    ) {
                        viewModel.removeMember(row.profile.uid)
                        menuFor = null
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.leave_chat_action)) },
            text = {
                Text(stringResource(if (isChannel) R.string.leave_channel_confirm else R.string.leave_group_confirm))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    viewModel.leave()
                }) { Text(stringResource(R.string.leave_chat_action), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            title = { Text(stringResource(R.string.delete_chat_action)) },
            text = {
                Text(stringResource(if (isChannel) R.string.delete_channel_confirm else R.string.delete_group_confirm))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.delete_chat_action), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (busy) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(36.dp), strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun MemberItem(row: MemberRow, onClick: () -> Unit) {
    val user = row.profile
    val name = user.displayName.ifBlank { stringResource(R.string.user_default_name) }
    val status = lastSeenLabel(user.lastSeen, user.hideLastSeen, user.isOnline)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(name = name, size = 46.dp, photoUrl = user.photoUrl, online = user.isOnline)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                VerifiedName(
                    text = if (row.isMe) "$name (${stringResource(R.string.you)})" else name,
                    style = MaterialTheme.typography.titleSmall,
                    verified = user.verified
                )
                if (status.isNotBlank()) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (user.isOnline) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (row.isOwner || row.isAdmin) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = stringResource(if (row.isOwner) R.string.role_owner else R.string.role_admin),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
/**
 * کارت اطلاعات پروفایل: برچسب کوچک خاکستری بالا و محتوا زیرش؛ همان چیدمان
 * «توضیحات» و «لینک دعوت» در تلگرام.
 */
@Composable
private fun InfoCard(
    label: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

private fun ActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DialogAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}
