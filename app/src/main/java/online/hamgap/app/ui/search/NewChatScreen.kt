package online.hamgap.app.ui.search

import online.hamgap.app.ui.components.VerifiedName
import online.hamgap.app.ui.components.bottomBarSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R
import online.hamgap.app.data.ChatLinks
import online.hamgap.app.data.LinkTarget
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.EmptyState
import online.hamgap.app.util.lastSeenLabel

/**
 * Contacts tab: a shortcut card (invite friends), then only the people the user already talks
 * to. Typing in the box finds one person by their number or people by their @username. The
 * round button at the bottom start opens the "new contact" sheet to find someone by number.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    onOpenChat: (String, String) -> Unit,
    onInvite: () -> Unit,
    /** باز کردن گروه یا کانالِ پیداشده از روی نام کاربری‌اش. */
    onOpenLink: (String) -> Unit = {},
    viewModel: NewChatViewModel = viewModel()
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val found by viewModel.results.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val mine by viewModel.myPeople.collectAsStateWithLifecycle()
    val opened by viewModel.openedChat.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showAdd by remember { mutableStateOf(false) }
    val searching = query.isNotBlank()

    LaunchedEffect(opened) {
        opened?.let { (chatId, peerUid) ->
            viewModel.consumeOpenedChat()
            onOpenChat(chatId, peerUid)
        }
    }
    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.contacts),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            // دکمه باید بالای نوار تب شناور بنشیند، نه زیر آن. Scaffold این صفحه با
            // WindowInsets صفر کار می‌کند، پس دکمه را تا لبه‌ی پایین می‌بُرد و روی
            // گوشی‌های سه‌دکمه‌ای زیر دکمه‌های ناوبری خود گوشی گم می‌شد. حالا به
            // اندازه‌ی نوار تب (به‌علاوه‌ی نوار ناوبری گوشی) بالا می‌آید.
            val lift = bottomBarSpace() - 20.dp
            FloatingActionButton(
                onClick = { showAdd = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.offset(y = -lift)
            ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = stringResource(R.string.add_contact))
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text(stringResource(R.string.search_username_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = null)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            Box(modifier = Modifier.fillMaxSize()) {
                if (searching) {
                    SearchBody(
                        state = found,
                        channels = channels,
                        query = query,
                        onRetry = viewModel::refresh,
                        onPick = viewModel::open,
                        onOpenChannel = onOpenLink
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomBarSpace() + 8.dp)
                    ) {
                        item(key = "invite") {
                            ShortcutRow(
                                icon = Icons.Outlined.PersonAdd,
                                tint = Color(0xFF2196F3),
                                title = stringResource(R.string.invite_friends),
                                onClick = onInvite
                            )
                        }
                        when {
                            mine.error != null -> item(key = "error") {
                                Text(
                                    text = mine.error.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                            mine.loading && mine.items.isEmpty() -> item(key = "loading") {
                                Box(
                                    Modifier.fillMaxWidth().padding(40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                                }
                            }
                            mine.items.isEmpty() -> item(key = "empty") {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = stringResource(R.string.contacts_empty_title),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.contacts_empty_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            else -> {
                                item(key = "header") {
                                    Text(
                                        text = stringResource(R.string.my_contacts),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                    )
                                }
                                items(mine.items, key = { it.uid }) { user ->
                                    UserRow(user = user, onClick = { viewModel.open(user) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddContactSheet(
            onDismiss = { showAdd = false },
            onOpenChat = { chatId, peerUid ->
                showAdd = false
                onOpenChat(chatId, peerUid)
            }
        )
    }
}

@Composable
private fun SearchBody(
    state: ListState<UserProfile>,
    channels: ListState<LinkTarget>,
    query: String,
    onRetry: () -> Unit,
    onPick: (UserProfile) -> Unit,
    onOpenChannel: (String) -> Unit
) {
    when {
        state.error != null -> EmptyState(
            icon = Icons.Outlined.ErrorOutline,
            title = stringResource(R.string.error_generic),
            subtitle = state.error,
            actionLabel = stringResource(R.string.retry),
            onAction = onRetry,
            isError = true
        )
        query.trim().removePrefix("@").length < 2 -> EmptyState(
            icon = Icons.Outlined.PersonSearch,
            title = stringResource(R.string.search_username_title),
            subtitle = stringResource(R.string.search_username_help)
        )
        state.loading && state.items.isEmpty() && channels.items.isEmpty() ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            }
        state.items.isEmpty() && channels.items.isEmpty() -> EmptyState(
            icon = Icons.Outlined.PersonSearch,
            title = stringResource(R.string.no_results),
            subtitle = stringResource(R.string.search_username_help)
        )
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomBarSpace() + 8.dp)
        ) {
            if (channels.items.isNotEmpty()) {
                item(key = "channels-header") {
                    Text(
                        text = stringResource(R.string.channels_results),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                items(channels.items, key = { "ch-" + it.chatId }) { target ->
                    ChannelRow(target = target, onClick = { onOpenChannel(target.link) })
                }
            }
            if (state.items.isNotEmpty()) {
                item(key = "header") {
                    Text(
                        text = stringResource(R.string.search_results),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                items(state.items, key = { it.uid }) { user ->
                    UserRow(user = user, showUsername = true, onClick = { onPick(user) })
                }
            }
        }
    }
}

/** یک ردیف گرد رنگی بالای فهرست (مثل «گروه جدید» و «کانال جدید»). */
@Composable
internal fun ShortcutRow(icon: ImageVector, tint: Color, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(tint, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text = title, style = MaterialTheme.typography.titleSmall)
    }
}

/** یک مخاطب در فهرست: عکس، نام و آخرین بازدید. */
@Composable
internal fun UserRow(user: UserProfile, showUsername: Boolean = false, onClick: () -> Unit) {
    val status = lastSeenLabel(user.lastSeen, user.hideLastSeen, user.isOnline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(
            name = user.displayName,
            size = 46.dp,
            photoUrl = user.photoUrl,
            online = user.isOnline
        )
        Spacer(Modifier.width(12.dp))
        Column {
            VerifiedName(
                text = user.displayName,
                style = MaterialTheme.typography.titleSmall,
                verified = user.verified,
            )
            val sub = if (showUsername && user.username.isNotBlank()) "@${user.username}" else status
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                // "@username" is Latin text: keep it left to right so the @ stays on the left.
                val isHandle = showUsername && user.username.isNotBlank()
                CompositionLocalProvider(
                    LocalLayoutDirection provides
                        if (isHandle) LayoutDirection.Ltr else LocalLayoutDirection.current
                ) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (user.isOnline && !showUsername) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** یک گروه یا کانال در نتیجه‌ی جست‌وجو: نام، نام کاربری و تعداد اعضا. */
@Composable
internal fun ChannelRow(target: LinkTarget, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(name = target.title, size = 46.dp, photoUrl = target.photoUrl)
        Spacer(Modifier.width(12.dp))
        Column {
            VerifiedName(
                text = target.title.ifBlank { target.link },
                style = MaterialTheme.typography.titleSmall,
                verified = target.verified
            )
            Text(
                text = if (target.type == "channel") {
                    stringResource(R.string.channel_subscribers, target.memberCount.toString())
                } else {
                    stringResource(R.string.group_members, target.memberCount.toString())
                } + " • " + ChatLinks.PREFIX + target.link,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
