package online.hamgap.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator

private const val MAX_MEMBERS = 199 // با سازنده ۲۰۰ نفر

/** ساخت گروه: نام، انتخاب اعضا از مخاطبین (کسانی که با آن‌ها گفت‌وگو داری) و دکمه‌ی ساخت. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGroupScreen(
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    viewModel: NewChatViewModel = viewModel()
) {
    val mine by viewModel.myPeople.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    val canCreate = name.isNotBlank() && selected.isNotEmpty() && !busy

    val create = {
        busy = true
        scope.launch {
            ServiceLocator.chatRepository.createGroup(name, selected.toList()).fold(
                onSuccess = { onCreated(it) },
                onFailure = {
                    busy = false
                    snackbar.showSnackbar(it.message?.takeIf { m -> m.isNotBlank() } ?: "ساخت گروه شکست خورد")
                }
            )
        }
        Unit
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                    }
                },
                title = {
                    Column {
                        Text("گروه جدید", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${selected.size} از $MAX_MEMBERS نفر",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (canCreate) create() },
                shape = CircleShape,
                containerColor = if (canCreate) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (canCreate) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.navigationBarsPadding()
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Check, contentDescription = "ساخت گروه")
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it },
                singleLine = true,
                placeholder = { Text("نام گروه") },
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
            Text(
                "اعضا را انتخاب کن",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (mine.items.isEmpty()) {
                Text(
                    "هنوز با کسی گفت‌وگو نداری. اول از «پیام جدید» یک مخاطب اضافه کن.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(mine.items, key = { it.uid }) { user ->
                    val on = user.uid in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = when {
                                    on -> selected - user.uid
                                    selected.size < MAX_MEMBERS -> selected + user.uid
                                    else -> selected
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.weight(1f)) { UserRow(user = user, onClick = null) }
                        Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(end = 16.dp))
                    }
                }
            }
        }
    }
}
