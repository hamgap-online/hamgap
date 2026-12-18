package online.hamgap.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R
import online.hamgap.app.data.GroupPerms
import online.hamgap.app.ui.components.Avatar

/** صفحه‌ی داخلی که روی همین مسیر باز است: ویرایش اصلی یا اختیارات. */
private enum class Page { MAIN, PERMS }

/**
 * ویرایش و مدیریت گروه، مثل تلگرام و فقط برای سازنده‌ی گروه.
 *
 * کار می‌کند: نام، عکس، توضیحات، اختیارات اعضا (متن، رسانه، افزودن کاربر، سنجاق،
 * تغییر اطلاعات)، شمار اعضا و «حذف گروه». بقیه‌ی ردیف‌ها (موضوع‌ها، واکنش‌ها، پیام
 * خوش‌آمدگویی، لینک دعوت، مدیران، انجمن، حالت آرام) فعلاً فقط چیدمان‌اند و پیام
 * «به‌زودی» نشان می‌دهند.
 */
@Composable
fun GroupEditScreen(
    chatId: String,
    onBack: () -> Unit,
    onClosed: () -> Unit,
    viewModel: GroupEditViewModel = viewModel(
        key = "edit-$chatId",
        factory = GroupEditViewModel.factory(chatId)
    )
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val group by viewModel.group.collectAsStateWithLifecycle(initialValue = null)
    val name by viewModel.name.collectAsStateWithLifecycle()
    val description by viewModel.description.collectAsStateWithLifecycle()
    val perms by viewModel.perms.collectAsStateWithLifecycle()
    val handle by viewModel.handle.collectAsStateWithLifecycle()
    val handleStatus by viewModel.handleStatus.collectAsStateWithLifecycle()
    val newPhoto by viewModel.newPhoto.collectAsStateWithLifecycle()
    val uploading by viewModel.uploading.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    val closed by viewModel.closed.collectAsStateWithLifecycle()

    var page by remember { mutableStateOf(Page.MAIN) }
    var askDelete by remember { mutableStateOf(false) }
    val soon = stringResource(R.string.coming_soon)

    LaunchedEffect(group) {
        group?.let { viewModel.seed(it.name, it.description, it.perms, it.username) }
    }
    LaunchedEffect(done) { if (done) onBack() }
    LaunchedEffect(closed) { if (closed) onClosed() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.changePhoto(context.applicationContext, uri)
    }

    val back: () -> Unit = {
        if (page == Page.PERMS) page = Page.MAIN else onBack()
    }

    // فقط سازنده اینجا کار دارد؛ اگر کسی دیگر باز کرد برگردد.
    val info = group
    if (info != null && info.createdBy != viewModel.myUid) {
        LaunchedEffect(Unit) { onBack() }
        return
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
                    RoundButton(onClick = back) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stringResource(
                            if (page == Page.PERMS) R.string.group_permissions else R.string.edit
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .height(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !saving && !uploading) { viewModel.save() }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (saving) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    text = stringResource(R.string.save),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (info == null || name == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (page == Page.MAIN) {
                // ---- نام، عکس و توضیحات ----
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.clickable(enabled = !uploading) {
                                pickPhoto.launch("image/*")
                            }
                        ) {
                            Avatar(
                                name = name.orEmpty(),
                                size = 84.dp,
                                photoUrl = newPhoto ?: info.photoUrl
                            )
                            if (uploading) {
                                CircularProgressIndicator(
                                    Modifier.size(84.dp).padding(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        TextField(
                            value = name.orEmpty(),
                            onValueChange = viewModel::setName,
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.group_name)) },
                            colors = plainFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !uploading) { pickPhoto.launch("image/*") }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.AddAPhoto,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.set_photo),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    TextField(
                        value = description.orEmpty(),
                        onValueChange = viewModel::setDescription,
                        placeholder = { Text(stringResource(R.string.group_description_hint)) },
                        colors = plainFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )
                }


                // ---- لینک عمومی: hamgap.online/نام ----
                Card {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            stringResource(R.string.group_public_link),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextField(
                            value = handle.orEmpty(),
                            onValueChange = viewModel::onHandleTyped,
                            singleLine = true,
                            prefix = { Text("hamgap.online/") },
                            placeholder = { Text("link") },
                            colors = plainFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val (statusText, statusColor) = when (val st = handleStatus) {
                            GroupEditViewModel.HandleStatus.Checking ->
                                stringResource(R.string.group_link_checking) to MaterialTheme.colorScheme.onSurfaceVariant
                            GroupEditViewModel.HandleStatus.Free ->
                                stringResource(R.string.group_link_free, handle.orEmpty()) to Color(0xFF2E7D32)
                            is GroupEditViewModel.HandleStatus.Problem ->
                                st.text to MaterialTheme.colorScheme.error
                            GroupEditViewModel.HandleStatus.None ->
                                stringResource(R.string.group_link_help) to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }

                // ---- نوع، تاریخچه، موضوع‌ها: فعلاً فقط چیدمان ----
                Card {
                    InfoRow(Icons.Outlined.Group, stringResource(R.string.group_type),
                        stringResource(R.string.group_private), onClick = null, soon = soon, snackbar = snackbar)
                    RowDivider()
                    InfoRow(Icons.Outlined.Chat, stringResource(R.string.chat_history),
                        stringResource(R.string.history_hidden), onClick = null, soon = soon, snackbar = snackbar)
                    RowDivider()
                    InfoRow(Icons.Outlined.Checklist, stringResource(R.string.topics), null,
                        onClick = null, soon = soon, snackbar = snackbar, trailingSwitch = true)
                }

                // ---- واکنش‌ها … اعضا ----
                Card {
                    InfoRow(Icons.Outlined.FavoriteBorder, stringResource(R.string.reactions),
                        stringResource(R.string.reactions_all), onClick = null, soon = soon, snackbar = snackbar)
                    RowDivider()
                    InfoRow(Icons.Outlined.PanTool, stringResource(R.string.welcome_message),
                        stringResource(R.string.off), onClick = null, soon = soon, snackbar = snackbar)
                    RowDivider()
                    val live = perms ?: GroupPerms()
                    val on = listOf(live.sendText, live.sendMedia, live.addUsers, live.pinMessages, live.changeInfo)
                        .count { it }
                    InfoRow(Icons.Outlined.VpnKey, stringResource(R.string.group_permissions),
                        "$on/5", onClick = { page = Page.PERMS }, soon = soon, snackbar = snackbar)
                    RowDivider()
                    InfoRow(Icons.Outlined.Link, stringResource(R.string.invite_links), "۱",
                        onClick = null, soon = soon, snackbar = snackbar)
                    RowDivider()
                    InfoRow(Icons.Outlined.AdminPanelSettings, stringResource(R.string.admins), "۱",
                        onClick = null, soon = soon, snackbar = snackbar)
                    RowDivider()
                    InfoRow(Icons.Outlined.Groups, stringResource(R.string.members),
                        info.members.size.toString(), onClick = onBack, soon = soon, snackbar = snackbar)
                }

                Card {
                    InfoRow(Icons.Outlined.Forum, stringResource(R.string.add_to_community), null,
                        onClick = null, soon = soon, snackbar = snackbar, accent = true)
                }
                Text(
                    text = stringResource(R.string.add_to_community_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Card {
                    Text(
                        text = stringResource(R.string.delete_group),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { askDelete = true }
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    )
                }
            } else {
                PermissionsPage(
                    perms = perms ?: GroupPerms(),
                    onChange = viewModel::setPerms
                )
            }
        }
    }

    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.delete_group)) },
            text = { Text(stringResource(R.string.delete_group_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    viewModel.deleteGroup()
                }) {
                    Text(
                        stringResource(R.string.delete_group),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { askDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/** «اختیارات»: اعضای این گروه چه کارهایی می‌توانند انجام دهند؟ */
@Composable
private fun PermissionsPage(perms: GroupPerms, onChange: (GroupPerms) -> Unit) {
    Card {
        Text(
            text = stringResource(R.string.members_can),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
        )
        SwitchRow(stringResource(R.string.perm_send_text), perms.sendText) {
            onChange(perms.copy(sendText = it))
        }
        RowDivider()
        SwitchRow(stringResource(R.string.perm_send_media), perms.sendMedia) {
            onChange(perms.copy(sendMedia = it))
        }
        RowDivider()
        SwitchRow(stringResource(R.string.perm_add_users), perms.addUsers) {
            onChange(perms.copy(addUsers = it))
        }
        RowDivider()
        SwitchRow(stringResource(R.string.perm_pin), perms.pinMessages) {
            onChange(perms.copy(pinMessages = it))
        }
        RowDivider()
        SwitchRow(stringResource(R.string.perm_change_info), perms.changeInfo) {
            onChange(perms.copy(changeInfo = it))
        }
    }
    Text(
        text = stringResource(R.string.perms_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    soon: String,
    snackbar: SnackbarHostState,
    trailingSwitch: Boolean = false,
    accent: Boolean = false
) {
    var toast by remember { mutableStateOf(false) }
    // onClick نبودن یعنی این ردیف هنوز ساخته نشده و «به‌زودی» نشان می‌دهد.
    LaunchedEffect(toast) {
        if (toast) {
            snackbar.showSnackbar(soon)
            toast = false
        }
    }
    val tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (onClick == null) toast = true else onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (accent) MaterialTheme.colorScheme.primary else Color.Unspecified,
            modifier = Modifier.weight(1f)
        )
        if (trailingSwitch) {
            Switch(checked = false, onCheckedChange = null, enabled = false)
        } else if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.size(44.dp)
    ) {
        IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) { content() }
    }
}

@Composable
private fun plainFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent
)
