package online.hamgap.app.ui.search

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

private const val LINK_HOST = "hamgap.online/"

/**
 * «تنظیمات گروه»: بعد از ✓ در «گروه جدید» باز می‌شود و گروه هنوز ساخته نشده است.
 * عمومی: لینک انتخابی با بررسی زنده. خصوصی: لینک دعوت تصادفی با کپی و اشتراک‌گذاری.
 * ✓ بالای همین صفحه گروه و لینکش را با هم می‌سازد.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSettingsScreen(
    name: String,
    members: List<String>,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    viewModel: GroupLinkViewModel = viewModel()
) {
    val isPublic by viewModel.isPublic.collectAsStateWithLifecycle()
    val handle by viewModel.handle.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val inviteUrl = "https://${LINK_HOST}+${viewModel.previewCode}"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text("تنظیمات گروه", style = MaterialTheme.typography.titleMedium) },
                actions = {
                    if (busy) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = { viewModel.create(name, members, onCreated) }) {
                            Icon(Icons.Outlined.Check, contentDescription = "ساخت گروه")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "نوع گروه",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            TypeRow(
                selected = isPublic,
                title = "گروه عمومی",
                subtitle = "گروه‌های عمومی با لینک پیدا می‌شوند و هر کسی می‌تواند به آن‌ها بپیوندد.",
                onClick = { viewModel.setPublic(true) }
            )
            TypeRow(
                selected = !isPublic,
                title = "گروه خصوصی",
                subtitle = "فقط از طریق لینک دعوت می‌توان به گروه‌های خصوصی پیوست.",
                onClick = { viewModel.setPublic(false) }
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            if (isPublic) {
                Text(
                    "لینک عمومی",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                // لینک لاتین است: فیلد چپ‌به‌راست و «hamgap.online/» ثابت در سمت چپ.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    TextField(
                        value = handle,
                        onValueChange = viewModel::onHandleTyped,
                        singleLine = true,
                        prefix = { Text(LINK_HOST, style = MaterialTheme.typography.titleMedium) },
                        placeholder = { Text("link") },
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            capitalization = KeyboardCapitalization.None
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )
                }
                val (text, color) = when (val st = status) {
                    GroupLinkViewModel.Status.Checking ->
                        "در حال بررسی نام…" to MaterialTheme.colorScheme.onSurfaceVariant
                    GroupLinkViewModel.Status.Free ->
                        "$handle در دسترس است." to Color(0xFF2E7D32)
                    is GroupLinkViewModel.Status.Problem -> st.text to MaterialTheme.colorScheme.error
                    GroupLinkViewModel.Status.None -> "" to MaterialTheme.colorScheme.onSurfaceVariant
                }
                if (text.isNotEmpty()) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                Text(
                    "اگر لینک دائمی بگذاری، دیگران می‌توانند گروه تو را پیدا کنند و به آن بپیوندند. " +
                        "می‌توانی از a–z، ۰–۹ و زیرخط استفاده کنی. حداقل طول مجاز ۵ نویسه است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                Text(
                    "لینک دعوت",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) {
                        Text(
                            "$LINK_HOST+${viewModel.previewCode}",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(inviteUrl))
                            scope.launch { snackbar.showSnackbar("لینک کپی شد") }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("کپی کردن")
                    }
                    Button(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, inviteUrl)
                            }
                            context.startActivity(Intent.createChooser(send, null))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("به اشتراک گذاری")
                    }
                }
                Text(
                    "افراد می‌توانند با استفاده از این لینک به گروه تو بپیوندند. بعداً می‌توانی لینک را باطل کنی. " +
                        "لینک بعد از ساخته شدن گروه فعال می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TypeRow(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
