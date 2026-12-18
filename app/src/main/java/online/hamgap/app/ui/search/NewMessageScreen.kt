package online.hamgap.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.R

/**
 * «پیام جدید»: مخاطبین واقعی (کسانی که با آن‌ها گفت‌وگو داریم) به ترتیب آخرین بازدید.
 * «گروه جدید» صفحه‌ی ساخت گروه را باز می‌کند؛ «کانال جدید» فعلاً فقط پیام «به‌زودی» نشان می‌دهد.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    onBack: () -> Unit,
    onOpenChat: (String, String) -> Unit,
    onNewGroup: () -> Unit,
    viewModel: NewChatViewModel = viewModel()
) {
    val mine by viewModel.myPeople.collectAsStateWithLifecycle()
    val opened by viewModel.openedChat.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val soon = {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar("به‌زودی فعال می‌شود")
        }
        Unit
    }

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
    LaunchedEffect(query == null) { if (query != null) focus.requestFocus() }

    // آنلاین‌ها اول، بعد تازه‌ترین بازدید؛ کسانی که زمان بازدیدشان پنهان است آخر.
    val people = remember(mine.items, query) {
        val q = query?.trim().orEmpty()
        mine.items
            .filter { q.isEmpty() || it.displayName.contains(q, ignoreCase = true) }
            .sortedByDescending { if (it.isOnline) Long.MAX_VALUE else it.lastSeen?.time ?: 0L }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (query != null) query = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                    }
                },
                title = {
                    if (query != null) {
                        TextField(
                            value = query.orEmpty(),
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text("جستجو در مخاطبین") },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        )
                    } else {
                        Text("پیام جدید", style = MaterialTheme.typography.titleMedium)
                    }
                },
                actions = {
                    IconButton(onClick = { query = if (query == null) "" else null }) {
                        Icon(
                            if (query == null) Icons.Outlined.Search else Icons.Outlined.Close,
                            contentDescription = null
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAdd = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.navigationBarsPadding()
            ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = stringResource(R.string.add_contact))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (query == null) item(key = "actions") {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    ActionRow(Icons.Outlined.Groups, Color(0xFF2196F3), "گروه جدید", onNewGroup)
                    ActionRow(Icons.Outlined.Campaign, Color(0xFF4CAF50), "کانال جدید", soon)
                }
            }
            item(key = "contacts") {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when {
                        mine.loading && mine.items.isEmpty() -> Box(
                            Modifier.fillMaxWidth().padding(40.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp) }
                        people.isEmpty() -> Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (query != null) "چیزی پیدا نشد" else stringResource(R.string.contacts_empty_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (query == null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.contacts_empty_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = "مرتب شده بر اساس آخرین زمان بازدید",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)
                            )
                            people.forEach { user ->
                                UserRow(user = user, onClick = { viewModel.open(user) })
                            }
                            Spacer(Modifier.height(8.dp))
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
private fun ActionRow(icon: ImageVector, tint: Color, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
