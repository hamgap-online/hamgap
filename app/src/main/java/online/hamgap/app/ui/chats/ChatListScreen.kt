package online.hamgap.app.ui.chats

import online.hamgap.app.ui.components.VerifiedName
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.platform.LocalContext
import online.hamgap.app.ui.components.UpdateBanner
import online.hamgap.app.ui.components.bottomBarSpace
import online.hamgap.app.ui.update.UpdateViewModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.EmptyState
import online.hamgap.app.util.fa
import online.hamgap.app.util.formatChatTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    onOpenChat: (String, String) -> Unit,
    onNewChat: () -> Unit,
    viewModel: ChatListViewModel = viewModel(),
    updateViewModel: UpdateViewModel = viewModel()
) {
    val state by viewModel.rows.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val connected by viewModel.connected.collectAsStateWithLifecycle()
    val updateRelease by updateViewModel.release.collectAsStateWithLifecycle()
    val updateMandatory by updateViewModel.mandatory.collectAsStateWithLifecycle()
    val updateDismissed by updateViewModel.dismissed.collectAsStateWithLifecycle()
    val updateProgress by updateViewModel.progress.collectAsStateWithLifecycle()
    val updateMessage by updateViewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { updateViewModel.check(context) }
    LaunchedEffect(updateMessage) {
        updateMessage?.let {
            snackbarHostState.showSnackbar(it)
            updateViewModel.clearMessage()
        }
    }
    var searching by rememberSaveable { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<ChatRowUi?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(searching) {
        if (searching) runCatching { focus.requestFocus() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // مثل تلگرام: پایین-چپ، دوربین کوچک روی دکمه‌ی گفت‌وگوی تازه. فعلاً فقط ظاهرشان
        // هست و کاری نمی‌کنند. بالای نوار پایین می‌نشینند تا زیرش نروند.
        floatingActionButton = {
            if (!searching) {
                Column(
                    modifier = Modifier.padding(bottom = bottomBarSpace()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = { },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
                    }
                    FloatingActionButton(
                        onClick = { },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(
                            Icons.Outlined.AddComment,
                            contentDescription = stringResource(R.string.start_chat)
                        )
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        TextField(
                            value = query,
                            onValueChange = viewModel::onQueryChange,
                            placeholder = { Text(stringResource(R.string.search_chats)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                            )
                        )
                    } else {
                        // مثل تلگرام: بدون اینترنت «در حال اتصال...»، وقتی لیست هنوز با سرور
                        // هماهنگ نشده «در حال به‌روزرسانی...»، وگرنه نام برنامه.
                        val titleRes = when {
                            !connected -> R.string.status_connecting
                            state.loading || state.fromCache -> R.string.status_updating
                            else -> R.string.app_name
                        }
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (searching) viewModel.onQueryChange("")
                        searching = !searching
                    }) {
                        Icon(
                            imageVector = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search_chats)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val update = updateRelease
            if (update != null && !updateDismissed) {
                UpdateBanner(
                    versionName = update.versionName,
                    mandatory = updateMandatory,
                    downloading = updateProgress >= 0,
                    progress = updateProgress,
                    onUpdate = { updateViewModel.update(context) },
                    onDismiss = { updateViewModel.dismiss(context) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.error != null -> EmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = stringResource(R.string.error_generic),
                    subtitle = state.error,
                    isError = true
                )
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                }
                state.items.isEmpty() && query.isNotBlank() -> EmptyState(
                    icon = Icons.Outlined.Search,
                    title = stringResource(R.string.no_results)
                )
                state.items.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = stringResource(R.string.no_chats_title),
                    subtitle = stringResource(R.string.no_chats),
                    actionLabel = stringResource(R.string.start_chat),
                    onAction = onNewChat
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomBarSpace() + 8.dp)
                ) {
                    items(state.items, key = { it.chat.chatId }) { row ->
                        ChatRow(
                            row = row,
                            myUid = viewModel.myUid,
                            onClick = { onOpenChat(row.chat.chatId, row.chat.peerUid) },
                            onLongClick = { toDelete = row }
                        )
                    }
                }
            }
            }
        }
    }

    toDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(row.name) },
            text = { Text(stringResource(R.string.delete_chat_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteChat(row.chat.chatId)
                    toDelete = null
                }) {
                    Text(
                        stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    val blockingUpdate = updateRelease
    if (updateMandatory && blockingUpdate != null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.update_mandatory_title)) },
            text = { Text(stringResource(R.string.update_mandatory_body)) },
            confirmButton = {
                TextButton(onClick = {
                    updateViewModel.update(context)
                }) {
                    Text(stringResource(R.string.update_now))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    row: ChatRowUi,
    myUid: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val chat = row.chat
    val unread = chat.unread
    val mine = chat.lastSenderId.isNotBlank() && chat.lastSenderId == myUid
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(name = row.name, size = 52.dp, photoUrl = row.photoUrl, online = row.online)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VerifiedName(
                        text = row.name,
                        style = MaterialTheme.typography.titleSmall,
                        verified = row.verified,
                        fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = chat.updatedAt.formatChatTime(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unread > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mine) {
                        Icon(
                            imageVector = Icons.Outlined.Done,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = chat.lastText.ifBlank { stringResource(R.string.no_messages_yet) },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unread > 0) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (unread > 0) {
                        Spacer(Modifier.width(8.dp))
                        UnreadBadge(unread)
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 80.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun UnreadBadge(count: Int) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(11.dp))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "+۹۹" else count.fa(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}
