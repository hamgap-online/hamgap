package online.hamgap.app.ui.profile

import android.content.Intent
import online.hamgap.app.ui.components.VerifiedName
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.bottomBarSpace
import online.hamgap.app.ui.components.ProfileActionTile
import online.hamgap.app.ui.components.ProfileInfoCard
import online.hamgap.app.ui.components.ProfileInfoEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onOpenSettings: () -> Unit = {},
    onEditInfo: () -> Unit = {},
    viewModel: ProfileViewModel = viewModel()
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val uploadingPhoto by viewModel.uploadingPhoto.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var showQr by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    val shareTitle = stringResource(R.string.share_profile)
    val copiedText = stringResource(R.string.username_copied)


    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.changePhoto(context.applicationContext, uri)
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.unknown_user)

    val statusText = if (profile?.hideLastSeen == true) stringResource(R.string.status_hidden)
    else stringResource(R.string.status_online)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // دو گزینه‌ی بالای صفحه مثل تلگرام: کد QR سمت چپ، سه‌نقطه سمت راست.
            ProfileTopBar(
                onShowQr = { showQr = true },
                onMenuClick = { menuOpen = true },
                onMenuAnchor = { menuAnchor = it }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = bottomBarSpace() + 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            // عکس دایره‌ای پروفایل؛ لمس آن عکس را عوض می‌کند.
            val avatarSize = 108.dp
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !uploadingPhoto) { pickPhoto.launch("image/*") }
            ) {
                Avatar(name = displayName, size = avatarSize, photoUrl = profile?.photoUrl)
                if (uploadingPhoto) {
                    Box(
                        modifier = Modifier
                            .size(avatarSize)
                            .background(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(36.dp),
                            strokeWidth = 3.dp,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            VerifiedName(
                text = displayName.orEmpty(),
                style = MaterialTheme.typography.headlineSmall,
                verified = profile?.verified == true,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(16.dp))

            // سه گزینه‌ی کارتی مثل نمونه: تنظیمات، ویرایش اطلاعات، تنظیم عکس.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProfileActionTile(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.settings),
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
                ProfileActionTile(
                    icon = Icons.Outlined.Edit,
                    label = stringResource(R.string.edit_info),
                    onClick = onEditInfo,
                    modifier = Modifier.weight(1f)
                )
                ProfileActionTile(
                    icon = Icons.Outlined.AddAPhoto,
                    label = stringResource(R.string.set_photo),
                    onClick = { if (!uploadingPhoto) pickPhoto.launch("image/*") },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            // کارت اطلاعات مثل تلگرام: شماره و نام کاربری، هر کدام مقدار پررنگ و برچسب کم‌رنگ.
            val phoneText = if (viewModel.phone.isBlank()) {
                stringResource(R.string.no_phone)
            } else {
                viewModel.phone
            }
            val usernameText = profile?.username.orEmpty()
            val phoneLabel = stringResource(R.string.phone_number)
            val usernameLabel = stringResource(R.string.username)
            ProfileInfoCard(
                rows = buildList {
                    add(ProfileInfoEntry(value = phoneText, label = phoneLabel))
                    if (usernameText.isNotBlank()) {
                        add(ProfileInfoEntry(value = "@" + usernameText, label = usernameLabel))
                    }
                }
            )
            }
        }

        // منوی سه‌نقطه: از کارت سه‌نقطه‌ی بالا-راست باز می‌شود.
        ProfileMenu(
            expanded = menuOpen,
            anchor = menuAnchor,
            onDismiss = { menuOpen = false },
            onShareProfile = {
                    val text = profileShareText(
                        name = profile?.displayName.orEmpty(),
                        username = profile?.username.orEmpty(),
                        phone = viewModel.phone
                    )
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(send, shareTitle))
                },
                onCopyUsername = {
                    val handle = profile?.username.orEmpty()
                    if (handle.isNotBlank()) {
                        clipboard.setText(AnnotatedString("@" + handle))
                        scope.launch { snackbar.showSnackbar(copiedText) }
                    }
                },
                onEditInfo = onEditInfo,
                onOpenSettings = onOpenSettings,
            canCopyUsername = !profile?.username.isNullOrBlank()
        )

        if (showQr) {
            ProfileQrDialog(
                name = displayName,
                username = profile?.username.orEmpty(),
                phone = viewModel.phone,
                onDismiss = { showQr = false }
            )
        }
    }

}
