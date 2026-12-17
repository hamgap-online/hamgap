package online.hamgap.app.ui.join

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R
import online.hamgap.app.data.ChatKind
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.util.fa
import online.hamgap.app.data.ChatLinks
import online.hamgap.app.ui.components.VerifiedName

/**
 * صفحه‌ی لینک گروه و کانال: پیش‌نمایش نام و تعداد اعضا و دکمه‌ی عضویت، مثل
 * تلگرام. اگر کاربر از قبل عضو باشد همین صفحه مستقیم گفت‌وگو را باز می‌کند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinScreen(
    link: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    viewModel: JoinViewModel = viewModel(key = "join-$link", factory = JoinViewModel.factory(link))
) {
    val target by viewModel.target.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val joining by viewModel.joining.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val openChat by viewModel.openChat.collectAsStateWithLifecycle()

    LaunchedEffect(openChat) { openChat?.let(onOpenChat) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            when {
                loading -> CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                target == null -> Text(
                    text = error ?: stringResource(R.string.link_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                else -> {
                    val info = target!!
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Avatar(name = info.title, size = 96.dp, photoUrl = info.photoUrl)
                        Spacer(Modifier.height(14.dp))
                        VerifiedName(
                            text = info.title.ifBlank { viewModel.link },
                            style = MaterialTheme.typography.headlineSmall,
                            verified = info.verified,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (info.type == ChatKind.CHANNEL) {
                                stringResource(R.string.channel_subscribers, info.memberCount.fa())
                            } else {
                                stringResource(R.string.group_members, info.memberCount.fa())
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = ChatLinks.PREFIX + viewModel.link,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (error != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = error!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = viewModel::join,
                            enabled = !joining,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (joining) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(stringResource(R.string.join_action))
                            }
                        }
                    }
                }
            }
        }
    }
}
