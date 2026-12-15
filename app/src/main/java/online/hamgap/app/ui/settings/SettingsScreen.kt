package online.hamgap.app.ui.settings

import online.hamgap.app.ui.components.VerifiedName
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.ServiceLocator
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.profile.ProfileViewModel
import online.hamgap.app.ui.theme.LocalThemeMode
import online.hamgap.app.ui.theme.LocalThemeModeSetter
import online.hamgap.app.ui.theme.ThemeMode
import online.hamgap.app.ui.theme.label
import online.hamgap.app.ui.update.UpdateViewModel
import online.hamgap.app.util.fa
import online.hamgap.app.notify.Notify
import online.hamgap.app.util.readHideLastSeen
import online.hamgap.app.util.readNotificationsEnabled
import online.hamgap.app.util.writeNotificationsEnabled
import online.hamgap.app.util.writeHideLastSeen

/** Icon tints of the settings rows, in the spirit of Telegram's coloured tiles. */
private val Blue = Color(0xFF2563EB)
private val Orange = Color(0xFFEA580C)
private val Green = Color(0xFF16A34A)
private val Purple = Color(0xFF7C3AED)
private val Grey = Color(0xFF64748B)

/**
 * Settings, opened from the profile tab. It follows Telegram: the account header sits on top
 * (photo, name, handle and address) and a single rounded card holds the coloured rows.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onEditInfo: () -> Unit = {},
    onAnnouncements: () -> Unit = {},
    profileViewModel: ProfileViewModel = viewModel(),
    updateViewModel: UpdateViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val profile by profileViewModel.profile.collectAsStateWithLifecycle()
    val uploadingPhoto by profileViewModel.uploadingPhoto.collectAsStateWithLifecycle()
    val message by profileViewModel.message.collectAsStateWithLifecycle()

    val themeMode = LocalThemeMode.current
    val setThemeMode = LocalThemeModeSetter.current
    var hideLastSeen by remember { mutableStateOf(readHideLastSeen(context)) }
    var notificationsEnabled by remember { mutableStateOf(readNotificationsEnabled(context)) }

    val updateRelease by updateViewModel.release.collectAsStateWithLifecycle()
    val updateMandatory by updateViewModel.mandatory.collectAsStateWithLifecycle()
    val updateChecking by updateViewModel.checking.collectAsStateWithLifecycle()
    val updateProgress by updateViewModel.progress.collectAsStateWithLifecycle()
    val updateMessage by updateViewModel.message.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { updateViewModel.check(context) }
    LaunchedEffect(updateMessage) {
        updateMessage?.let {
            snackbar.showSnackbar(it)
            updateViewModel.clearMessage()
        }
    }

    var updateDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var privacyDialog by remember { mutableStateOf(false) }
    var aboutDialog by remember { mutableStateOf(false) }
    var signOutDialog by remember { mutableStateOf(false) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) profileViewModel.changePhoto(context.applicationContext, uri)
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            profileViewModel.clearMessage()
        }
    }

    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val version = versionName.toPersianVersion()

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.unknown_user)
    val username = profile?.username.orEmpty()
    val phone = profileViewModel.phone
    val details = listOf(
        if (username.isBlank()) "" else "@" + username,
        phone
    ).filter { it.isNotBlank() }.joinToString(" · ")

    val availableUpdate = updateRelease
    val updateSubtitle = when {
        updateChecking -> stringResource(R.string.update_checking)
        availableUpdate != null -> stringResource(R.string.update_available_body, availableUpdate.versionName)
        else -> stringResource(R.string.update_latest)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            // Same floating header as the chat and edit-info pages: back card on the left.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp)
                        .padding(top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(44.dp)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.settings),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Keeps the title centred against the back card.
                    Spacer(Modifier.size(44.dp))
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Account header: photo with a camera badge, name and handle, tapping it edits info.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onEditInfo() }
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Box {
                    Avatar(name = displayName, size = 88.dp, photoUrl = profile?.photoUrl)
                    if (uploadingPhoto) {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(enabled = !uploadingPhoto) { pickPhoto.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddAPhoto,
                            contentDescription = stringResource(R.string.set_photo),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                VerifiedName(
                    text = displayName.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    verified = profile?.verified == true,
                )
                if (details.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    // «@username» لاتین است؛ بلوک را چپ‌به‌راست می‌چینیم تا «@name»
                    // به‌جای «name@» نمایش داده شود.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            SettingsCard {
                SettingsTile(
                    icon = Icons.Outlined.Person,
                    tint = Blue,
                    title = stringResource(R.string.account),
                    subtitle = stringResource(R.string.settings_account_hint),
                    onClick = onEditInfo
                )
                Divider()
                SettingsTile(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    tint = Orange,
                    title = stringResource(R.string.settings_chats),
                    subtitle = stringResource(R.string.settings_chats_hint),
                    onClick = { themeDialog = true }
                )
                Divider()
                SettingsTile(
                    icon = Icons.Outlined.Lock,
                    tint = Green,
                    title = stringResource(R.string.settings_privacy),
                    subtitle = stringResource(R.string.settings_privacy_hint),
                    onClick = { privacyDialog = true }
                )
                Divider()
                // پیام‌های عمومی مدیریت؛ همان‌هایی که به‌صورت اعلان هم می‌آیند.
                SettingsTile(
                    icon = Icons.Outlined.Campaign,
                    tint = Purple,
                    title = stringResource(R.string.announcements),
                    subtitle = stringResource(R.string.announcements_hint),
                    onClick = onAnnouncements
                )
                Divider()
                SettingsTile(
                    icon = Icons.Outlined.Language,
                    tint = Purple,
                    title = stringResource(R.string.settings_language),
                    subtitle = stringResource(R.string.persian),
                    value = "",
                    showChevron = false
                )
                Divider()
                SettingsTile(
                    icon = Icons.Outlined.SystemUpdate,
                    tint = Blue,
                    title = stringResource(R.string.update_title),
                    subtitle = updateSubtitle,
                    onClick = { updateDialog = true }
                )
                Divider()
                SettingsTile(
                    icon = Icons.Outlined.Info,
                    tint = Grey,
                    title = stringResource(R.string.about),
                    subtitle = stringResource(R.string.version, version),
                    onClick = { aboutDialog = true }
                )
                Divider()
                SettingsTile(
                    icon = Icons.AutoMirrored.Outlined.ExitToApp,
                    tint = MaterialTheme.colorScheme.error,
                    title = stringResource(R.string.sign_out),
                    subtitle = "",
                    danger = true,
                    showChevron = false,
                    onClick = { signOutDialog = true }
                )
            }
        }
    }

    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text(stringResource(R.string.appearance)) },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeMode.entries.forEach { option ->
                        FilterChip(
                            selected = option == themeMode,
                            onClick = {
                                setThemeMode(option)
                                themeDialog = false
                            },
                            label = { Text(option.label()) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { themeDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    if (privacyDialog) {
        AlertDialog(
            onDismissRequest = { privacyDialog = false },
            title = { Text(stringResource(R.string.settings_privacy)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.show_last_seen),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = !hideLastSeen,
                            onCheckedChange = { visible ->
                                hideLastSeen = !visible
                                writeHideLastSeen(context, hideLastSeen)
                                scope.launch {
                                    ServiceLocator.userRepository.setHideLastSeen(hideLastSeen)
                                    if (visible) ServiceLocator.userRepository.touchLastSeen(false)
                                }
                            }
                        )
                    }
                    Text(
                        text = stringResource(R.string.show_last_seen_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.notifications_title),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { enabled ->
                                notificationsEnabled = enabled
                                writeNotificationsEnabled(context, enabled)
                                Notify.setEnabled(enabled)
                                if (enabled) scope.launch { Notify.requestPermission() }
                            }
                        )
                    }
                    Text(
                        text = stringResource(R.string.notifications_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { privacyDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    if (aboutDialog) {
        AlertDialog(
            onDismissRequest = { aboutDialog = false },
            title = { Text(stringResource(R.string.app_name)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.version, version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { aboutDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    if (updateDialog) {
        AlertDialog(
            onDismissRequest = { updateDialog = false },
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.update_current, version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    if (availableUpdate != null) {
                        Text(
                            text = stringResource(
                                R.string.update_available_body,
                                availableUpdate.versionName
                            ),
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (availableUpdate.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = availableUpdate.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (updateProgress >= 0) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { updateProgress.coerceIn(0, 100) / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.update_downloading,
                                    updateProgress.coerceIn(0, 100)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = if (updateChecking) {
                                stringResource(R.string.update_checking)
                            } else {
                                stringResource(R.string.update_latest)
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (updateMandatory && availableUpdate != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.update_mandatory_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                if (availableUpdate != null) {
                    TextButton(
                        onClick = { updateViewModel.update(context) },
                        enabled = updateProgress < 0
                    ) {
                        Text(stringResource(R.string.update_now))
                    }
                } else {
                    TextButton(onClick = { updateDialog = false }) {
                        Text(stringResource(R.string.close))
                    }
                }
            },
            dismissButton = {
                if (availableUpdate != null) {
                    TextButton(onClick = { updateDialog = false }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            }
        )
    }

    if (signOutDialog) {
        AlertDialog(
            onDismissRequest = { signOutDialog = false },
            title = { Text(stringResource(R.string.sign_out)) },
            text = { Text(stringResource(R.string.sign_out_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    signOutDialog = false
                    ServiceLocator.signOut()
                }) {
                    Text(
                        text = stringResource(R.string.sign_out),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { signOutDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private fun String.toPersianVersion(): String =
    if (isBlank()) "" else map { if (it in '0'..'9') it.digitToInt().fa() else it.toString() }.joinToString("")

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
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
private fun Divider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 60.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

@Composable
private fun SettingsTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    value: String = "",
    danger: Boolean = false,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (value.isNotBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Outlined.ChevronLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
