package online.hamgap.app.ui.groups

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.util.fa
import online.hamgap.app.data.ChatLinks

/**
 * ویرایش گروه یا کانال برای سازنده و مدیرها، همان چیدمان تلگرام: بالا نام و
 * توضیح، زیرش ردیف‌هایی با عدد (مدیران، اعضا)، و پایین «حذف گروه».
 *
 * «ذخیره» بالا سمت چپ است و تا چیزی عوض نشده خاموش می‌ماند. ردیف مدیران و حذف
 * فقط برای سازنده است؛ مدیر عادی فقط نام، توضیح و افزودن عضو را می‌بیند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupEditScreen(
    chatId: String,
    onBack: () -> Unit,
    onAddMembers: () -> Unit,
    onOpenMembers: () -> Unit,
    onGone: () -> Unit,
    viewModel: GroupViewModel = viewModel(key = "group-$chatId", factory = GroupViewModel.factory(chatId))
) {
    val chat by viewModel.chat.collectAsStateWithLifecycle()
    val title by viewModel.title.collectAsStateWithLifecycle()
    val about by viewModel.about.collectAsStateWithLifecycle()
    val link by viewModel.link.collectAsStateWithLifecycle()
    val dirty by viewModel.dirty.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    val isOwner by viewModel.isOwner.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.changePhoto(context.applicationContext, uri)
    }

    LaunchedEffect(finished) {
        if (finished) {
            viewModel.consumeFinished()
            onBack()
        }
    }
    LaunchedEffect(gone) { if (gone) onGone() }
    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }

    val info = chat
    val isChannel = info?.isChannel == true
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = MaterialTheme.colorScheme.primary,
        unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceVariant
    )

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
                title = {
                    Text(stringResource(R.string.edit), style = MaterialTheme.typography.titleLarge)
                },
                actions = {
                    TextButton(onClick = viewModel::saveDetails, enabled = dirty && !busy) {
                        Text(stringResource(R.string.save))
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // نام، عکس و توضیح
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(
                            name = title.ifBlank { info.title },
                            size = 64.dp,
                            photoUrl = info.photoUrl,
                            modifier = Modifier.clickable { pickPhoto.launch("image/*") }
                        )
                        Spacer(Modifier.width(8.dp))
                        TextField(
                            value = title,
                            onValueChange = viewModel::onTitleChange,
                            label = {
                                Text(stringResource(if (isChannel) R.string.channel_name else R.string.group_name))
                            },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    TextField(
                        value = about,
                        onValueChange = viewModel::onAboutChange,
                        placeholder = { Text(stringResource(R.string.group_about)) },
                        minLines = 2,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                    if (info.isMany) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // مثل تلگرام: پیشوند سمت چپ، فیلد سمت راست
                            TextField(
                                value = link,
                                onValueChange = viewModel::onLinkChange,
                                label = { Text(stringResource(R.string.public_link)) },
                                placeholder = { Text(stringResource(R.string.public_link_hint)) },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = ChatLinks.PREFIX,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ردیف‌های عددی، مثل تلگرام
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    if (isOwner) {
                        InfoRow(
                            icon = Icons.Outlined.AdminPanelSettings,
                            label = stringResource(R.string.admins),
                            value = info.adminIds.size.fa(),
                            onClick = onOpenMembers
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                    InfoRow(
                        icon = Icons.Outlined.Group,
                        label = stringResource(if (isChannel) R.string.subscribers else R.string.members),
                        value = info.memberIds.size.fa(),
                        onClick = onOpenMembers
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    InfoRow(
                        icon = Icons.Outlined.PersonAdd,
                        label = stringResource(if (isChannel) R.string.add_subscribers else R.string.add_members),
                        value = "",
                        accent = true,
                        onClick = onAddMembers
                    )
                }
            }

            Text(
                text = stringResource(
                    if (isOwner) R.string.edit_owner_hint else R.string.edit_admin_hint
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            if (isOwner) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.clickable { confirmDelete = true }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.delete_chat_action),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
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
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
