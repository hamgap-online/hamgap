package online.hamgap.app.ui.chat.composer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.util.FilePicker
import online.hamgap.app.util.VoiceRecorder
import online.hamgap.app.util.fileSizeLabel
import online.hamgap.app.util.toPersianDigits
import java.io.File
import kotlin.math.abs

/** What the user picked but has not sent yet, so it can be removed before sending. */
private class PendingAttachment(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mime: String
) {
    val isImage: Boolean get() = mime.startsWith("image/")
}

/**
 * The Telegram style message composer: one rounded white bar with emoji, text, attachment and
 * a round button that is a microphone while the field is empty and a send arrow once there is
 * something to send.
 *
 * Everything here talks to the existing chat code: text goes to the same send call, attachments
 * go through the same upload path, and a recorded voice note is sent as a normal file message.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageComposer(
    uploading: Boolean,
    onSendText: (String) -> Unit,
    onSendImage: (Uri) -> Unit,
    onSendFile: (Uri) -> Unit,
    onSendVoice: (File) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldFocus = remember { FocusRequester() }

    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var pending by remember { mutableStateOf<PendingAttachment?>(null) }
    var emojiOpen by rememberSaveable { mutableStateOf(false) }
    var attachOpen by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var cancelArmed by remember { mutableStateOf(false) }
    var elapsed by remember { mutableStateOf(0L) }

    var micGranted by remember { mutableStateOf(hasMic(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (!granted) onError(context.getString(R.string.mic_permission_denied))
    }

    // Leaving the screen must never leave the recorder running.
    DisposableEffect(Unit) {
        onDispose { recorder.cancel() }
    }

    val pickMeta: (Uri) -> PendingAttachment? = remember(context) {
        { uri ->
            val meta = FilePicker.describe(context, uri)
            PendingAttachment(uri, meta.name, meta.size, meta.mime)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pickMeta(uri)?.let { pending = it }
    }
    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pickMeta(uri)?.let { pending = it }
    }

    fun submit() {
        if (sending) return
        val text = draft.text.trim()
        val attachment = pending
        if (text.isEmpty() && attachment == null) return
        sending = true
        draft = TextFieldValue("")
        pending = null
        emojiOpen = false
        if (text.isNotEmpty()) onSendText(text)
        attachment?.let { att ->
            if (att.isImage) onSendImage(att.uri) else onSendFile(att.uri)
        }
        // A short lock keeps a fast double tap from sending twice.
        scope.launch {
            delay(600)
            sending = false
        }
    }

    fun insertEmoji(emoji: String) {
        val selection = draft.selection
        val start = minOf(selection.start, selection.end).coerceIn(0, draft.text.length)
        val end = maxOf(selection.start, selection.end).coerceIn(start, draft.text.length)
        val newText = draft.text.substring(0, start) + emoji + draft.text.substring(end)
        draft = TextFieldValue(newText, selection = TextRange(start + emoji.length))
    }

    // The timer drives the recording bar and stops by itself at the limit.
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        while (true) {
            elapsed = recorder.elapsedMs
            if (elapsed >= VoiceRecorder.MAX_MS) {
                recording = false
                cancelArmed = false
                val file = recorder.stop()
                elapsed = 0L
                if (file != null) onSendVoice(file)
                break
            }
            delay(100)
        }
    }

    val voiceSender by rememberUpdatedState(onSendVoice)
    val errorReporter by rememberUpdatedState(onError)
    val grantedNow by rememberUpdatedState(micGranted)
    val tooShort = stringResource(R.string.voice_too_short)
    val startFailed = stringResource(R.string.voice_start_failed)

    // Press and hold to record, slide away to cancel, release to send.
    val micModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!grantedNow) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return@awaitEachGesture
            }
            if (recorder.start().isFailure) {
                errorReporter(startFailed)
                return@awaitEachGesture
            }
            recording = true
            cancelArmed = false
            val threshold = 110.dp.toPx()
            var cancelled = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                cancelled = abs(dx) > threshold || dy < -threshold
                if (cancelled != cancelArmed) cancelArmed = cancelled
                if (!change.pressed) {
                    change.consume()
                    break
                }
            }
            if (!recording) return@awaitEachGesture // stopped by the time limit
            recording = false
            cancelArmed = false
            if (cancelled) {
                recorder.cancel()
                elapsed = 0L
            } else {
                val file = recorder.stop()
                elapsed = 0L
                if (file == null) errorReporter(tooShort) else voiceSender(file)
            }
        }
    }

    val canSend = draft.text.isNotBlank() || pending != null

    Column(modifier = modifier) {
        if (uploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (recording) {
            RecordingBar(elapsedMs = elapsed, cancelArmed = cancelArmed)
        }

        pending?.let { attachment ->
            PendingCard(
                attachment = attachment,
                onRemove = { pending = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 6.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 8.dp)
        ) {
            // Laid out left to right like Telegram, whatever the app language is: emoji on the
            // left, the round button on the right, separate from the text pill.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            ComposerIcon(
                                icon = Icons.Outlined.Mood,
                                description = stringResource(R.string.emoji),
                                onClick = {
                                    if (emojiOpen) {
                                        emojiOpen = false
                                        fieldFocus.requestFocus()
                                    } else {
                                        emojiOpen = true
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                    }
                                }
                            )

                            Box(modifier = Modifier.weight(1f)) {
                                ComposerField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    onFocus = { emojiOpen = false },
                                    onSubmit = { submit() },
                                    focusRequester = fieldFocus
                                )
                            }

                            ComposerIcon(
                                icon = Icons.Outlined.AttachFile,
                                description = stringResource(R.string.attach_file),
                                onClick = { attachOpen = true }
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = canSend,
                        transitionSpec = {
                            (fadeIn(tween(120)) + scaleIn(initialScale = 0.8f)) togetherWith
                                (fadeOut(tween(90)) + scaleOut(targetScale = 0.8f))
                        },
                        label = "composer-button"
                    ) { showSend ->
                        if (showSend) {
                            RoundButton(
                                icon = Icons.AutoMirrored.Outlined.Send,
                                description = stringResource(R.string.send),
                                onClick = { submit() }
                            )
                        } else {
                            RoundButton(
                                icon = Icons.Outlined.Mic,
                                description = stringResource(R.string.record_voice),
                                onClick = null,
                                modifier = micModifier
                            )
                        }
                    }
                }
            }
        }

        if (emojiOpen) {
                                emojiOpen = false
                                fieldFocus.requestFocus()
                            } else {
                                emojiOpen = true
                                focusManager.clearFocus()
                                keyboard?.hide()
                            }
                        }
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        ComposerField(
                            value = draft,
                            onValueChange = { draft = it },
                            onFocus = { emojiOpen = false },
                            onSubmit = { submit() },
                            focusRequester = fieldFocus
                        )
                    }

                    ComposerIcon(
                        icon = Icons.Outlined.AttachFile,
                        description = stringResource(R.string.attach_file),
                        onClick = { attachOpen = true }
                    )

                    AnimatedContent(
                        targetState = canSend,
                        transitionSpec = {
                            (fadeIn(tween(120)) + scaleIn(initialScale = 0.8f)) togetherWith
                                (fadeOut(tween(90)) + scaleOut(targetScale = 0.8f))
                        },
                        label = "composer-button"
                    ) { showSend ->
                        if (showSend) {
                            RoundButton(
                                icon = Icons.AutoMirrored.Outlined.Send,
                                description = stringResource(R.string.send),
                                onClick = { submit() }
                            )
                        } else {
                            RoundButton(
                                icon = Icons.Outlined.Mic,
                                description = stringResource(R.string.record_voice),
                                onClick = null,
                                modifier = micModifier
                            )
                        }
                    }
                }
            }
        }

        if (emojiOpen) {
            EmojiPanel(
                onPick = { insertEmoji(it) },
                modifier = Modifier.navigationBarsPadding()
            )
        }
    }

    if (attachOpen) {
        ModalBottomSheet(
            onDismissRequest = { attachOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
            ) {
                SheetOption(Icons.Outlined.Image, stringResource(R.string.photo)) {
                    attachOpen = false
                    scope.launch {
                        delay(220)
                        imagePicker.launch("image/*")
                    }
                }
                SheetOption(Icons.Outlined.Videocam, stringResource(R.string.video)) {
                    attachOpen = false
                    scope.launch {
                        delay(220)
                        documentPicker.launch(arrayOf("video/*"))
                    }
                }
                SheetOption(Icons.Outlined.InsertDriveFile, stringResource(R.string.file)) {
                    attachOpen = false
                    scope.launch {
                        delay(220)
                        documentPicker.launch(arrayOf("*/*"))
                    }
                }
            }
        }
    }
}

private fun hasMic(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

/** Text field with no inner box: the white pill is the only background. */
@Composable
private fun ComposerField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onFocus: () -> Unit,
    onSubmit: () -> Unit,
    focusRequester: FocusRequester
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.text.isEmpty()) {
            Text(
                text = stringResource(R.string.message_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { if (it.isFocused) onFocus() }
                .onPreviewKeyEvent { event ->
                    val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
                        onSubmit()
                        true
                    } else {
                        false
                    }
                },
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = colors.onSurface,
                textDirection = TextDirection.Content
            ),
            cursorBrush = SolidColor(colors.primary),
            maxLines = 6,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
            keyboardActions = KeyboardActions()
        )
    }
}

@Composable
private fun ComposerIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}

/** The round blue button: microphone while empty, send arrow once there is something to send. */
@Composable
private fun RoundButton(
    icon: ImageVector,
    description: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    // A null onClick means the gesture is handled by the caller (press and hold to record),
    // so no click detector is added here.
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .padding(2.dp)
            .size(50.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .then(clickable),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun PendingCard(
    attachment: PendingAttachment,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (attachment.isImage) {
                    AsyncImage(
                        model = attachment.uri,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = attachment.size.fileSizeLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cancel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun RecordingBar(elapsedMs: Long, cancelArmed: Boolean) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (cancelArmed) MaterialTheme.colorScheme.error else Color(0xFFE53935))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = durationLabel(elapsedMs),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (cancelArmed) stringResource(R.string.release_to_cancel)
                else stringResource(R.string.slide_to_cancel),
                style = MaterialTheme.typography.labelSmall,
                color = if (cancelArmed) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SheetOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(16.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}

private fun durationLabel(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return (if (minutes < 10) "0$minutes" else "$minutes") + ":" +
        (if (seconds < 10) "0$seconds" else "$seconds").toPersianDigits()
}
