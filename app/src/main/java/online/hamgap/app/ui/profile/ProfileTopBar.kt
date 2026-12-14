package online.hamgap.app.ui.profile

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import online.hamgap.app.R

/**
 * Top of the profile page: the QR card on the left and the "more" card on the right, both their
 * own floating round cards like the back button of the editing pages. The row is locked left to
 * right so the two never swap places when the app runs right to left.
 */
@Composable
fun ProfileTopBar(
    onShowQr: () -> Unit,
    onShareProfile: () -> Unit,
    onCopyUsername: () -> Unit,
    onEditInfo: () -> Unit,
    onOpenSettings: () -> Unit,
    canCopyUsername: Boolean = true
) {
    var menuOpen by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp)
                .padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FloatingIconCard(
                onClick = onShowQr,
                description = stringResource(R.string.my_qr_code)
            ) {
                Icon(
                    Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Box {
                FloatingIconCard(
                    onClick = { menuOpen = true },
                    description = stringResource(R.string.more)
                ) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                // منوی فارسی، پس داخل خودش راست‌به‌چپ می‌مانیم.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_info)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Edit, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                onEditInfo()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.share_profile)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Share, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                onShareProfile()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.copy_username)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                            },
                            enabled = canCopyUsername,
                            onClick = {
                                menuOpen = false
                                onCopyUsername()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Settings, contentDescription = null)
                            },
                            onClick = {
                                menuOpen = false
                                onOpenSettings()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** One floating round card with a single icon, the same shape used by the editing pages. */
@Composable
private fun FloatingIconCard(
    onClick: () -> Unit,
    description: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.size(44.dp)
    ) {
        IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    }
}

/**
 * Card that shows the profile as a QR code. The code carries a small contact card, so any phone
 * camera that scans it offers to save the person instead of showing a meaningless line of text.
 */
@Composable
fun ProfileQrDialog(
    name: String,
    username: String,
    phone: String,
    onDismiss: () -> Unit
) {
    val payload = remember(name, username, phone) {
        profileVCard(name = name, username = username, phone = phone)
    }
    val bitmap = remember(payload) { qrBitmap(payload) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.my_qr_code),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(14.dp))

                // پس‌زمینه همیشه روشن است تا کد در حالت شب هم خوانده شود.
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    modifier = Modifier.size(236.dp)
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.my_qr_code),
                        modifier = Modifier.fillMaxSize().padding(14.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (username.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "@" + username,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.qr_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

/** Text that the "share profile" row of the menu hands to the system share sheet. */
fun profileShareText(name: String, username: String, phone: String): String {
    val lines = buildList {
        if (name.isNotBlank()) add(name)
        if (username.isNotBlank()) add("@" + username)
        if (phone.isNotBlank()) add(phone)
    }
    return lines.joinToString("\n")
}

/** vCard 3.0 body of the profile; the QR code and the share sheet both use it. */
fun profileVCard(name: String, username: String, phone: String): String = buildString {
    append("BEGIN:VCARD\n")
    append("VERSION:3.0\n")
    append("FN:").append(name.replace("\n", " ")).append('\n')
    if (phone.isNotBlank()) append("TEL;TYPE=CELL:").append(phone).append('\n')
    if (username.isNotBlank()) append("X-HAMGAP:").append(username).append('\n')
    append("END:VCARD")
}

private fun qrBitmap(content: String, sizePx: Int = 720): Bitmap {
    val hints = mapOf<EncodeHintType, Any>(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 1
    )
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val pixels = IntArray(sizePx * sizePx)
    for (y in 0 until sizePx) {
        val row = y * sizePx
        for (x in 0 until sizePx) {
            pixels[row + x] = if (matrix[x, y]) {
                android.graphics.Color.BLACK
            } else {
                android.graphics.Color.WHITE
            }
        }
    }
    return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
}
