package online.hamgap.app.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallMade
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R

private val FieldBg @Composable get() = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

/**
 * ورود و ثبت‌نام با شماره موبایل، با چیدمانی مثل پیام‌رسان‌های معروف: یک کادر گرد که
 * سمت چپ پرچم و کد کشور دارد و بعد شماره، دکمه‌ی «بعدی»، و بعد از ارسال کد، شش خانه‌ی
 * جدا برای کد. ثبت‌نام از ورود جدا نیست: هر شماره‌ی تازه در اولین تأیید کد ساخته می‌شود و
 * بعد از تأیید خودِ AuthGateViewModel صفحه بعد را باز می‌کند.
 */
@Composable
fun PhoneLoginScreen(viewModel: PhoneLoginViewModel = viewModel()) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val codeStep by viewModel.codeStep.collectAsStateWithLifecycle()
    val wait by viewModel.wait.collectAsStateWithLifecycle()
    val rejected by viewModel.codeRejected.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    var countryIso by rememberSaveable { mutableStateOf(DefaultCountry.iso) }
    var number by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var confirmEdit by rememberSaveable { mutableStateOf(false) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    // کد کشور دستی هم ویرایش می‌شود؛ پرچم از روی کد پیدا می‌شود (برای کدِ مشترک، انتخابِ لیست می‌ماند).
    var dial by rememberSaveable { mutableStateOf(DefaultCountry.dial) }
    var editingDial by rememberSaveable { mutableStateOf(false) }
    val country = Countries.firstOrNull { it.iso == countryIso && it.dial == dial }
        ?: Countries.firstOrNull { it.dial == dial }

    // هر بار که این صفحه از نو باز می‌شود (مثلاً بلافاصله بعد از خروج از حساب) فرم خالی
    // است و روی قدم شماره می‌ایستد. چرخاندن گوشی این پرچم را از دست نمی‌دهد.
    var primed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!primed) {
            viewModel.reset()
            primed = true
        }
    }

    // کد نادرست: خانه‌ها همان لحظه خالی می‌شوند تا کاربر دوباره بنویسد، نه اینکه شش رقم
    // اشتباه را یکی‌یکی پاک کند. پیام خطا سر جایش می‌ماند تا معلوم باشد چه شد.
    LaunchedEffect(rejected) {
        if (rejected > 0) code = ""
    }

    // «بعدی» اول کارت انتخاب روش را باز می‌کند؛ شماره‌ی ناقص کارت را باز نمی‌کند.
    val askChannel = {
        focus.clearFocus()
        val problem = viewModel.phoneProblem(dial, number)
        localError = problem
        if (problem == null) choosing = true
    }
    // فعلاً تنها راه فعال همین است؛ پیامک و تلگرام در کارت مرده‌اند.
    val send = {
        choosing = false
        viewModel.sendCode(dial, number)
    }
    val verify = { entered: String ->
        focus.clearFocus()
        viewModel.verify(entered)
    }

    // تم روشن: سفید خالص؛ تم تیره همان رنگ تیره می‌ماند.
    val pageColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
        MaterialTheme.colorScheme.background else Color.White
    Surface(modifier = Modifier.fillMaxSize(), color = pageColor) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // بالای صفحه خالی می‌ماند تا لوگو و متن‌ها وسط بالا بنشینند.
            Spacer(Modifier.weight(0.5f))
            Box(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 6.dp)) {
                if (codeStep) {
                    // در چیدمان راست‌به‌چپ سمت راست می‌نشیند و فلشش رو به راست است.
                    IconButton(
                        onClick = { confirmEdit = true },
                        enabled = !busy,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "بازگشت")
                    }
                }
            }
            // لوگوی بدون پس‌زمینه؛ در تم روشن با آبی اصلی برند، در تم تیره با رنگ تأکید
            // تا روی زمینه‌ی تیره گم نشود.
            val darkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
            Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                colorFilter = if (darkSurface) ColorFilter.tint(MaterialTheme.colorScheme.primary) else null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(24.dp))
            // فعلاً تنها راه ارسال واتساپ است؛ با افزودن راه‌های دیگر همین نام عوض می‌شود.
            val channel = stringResource(R.string.channel_name_whatsapp)
            Text(
                text = if (codeStep) stringResource(R.string.otp_sent_title, channel)
                else stringResource(R.string.phone_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            if (codeStep) {
                val grey = MaterialTheme.colorScheme.onSurfaceVariant
                val small = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 22.sp)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy) { confirmEdit = true }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.otp_sent_line, channel), style = small, color = grey)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.edit_number),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                val suffix = stringResource(R.string.otp_sent_suffix)
                val blue = MaterialTheme.colorScheme.primary
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = blue, fontWeight = FontWeight.Bold)) {
                            // شماره چپ‌به‌راست می‌ماند.
                            append("\u2066+" + persianDigits(dial + " " + number) + "\u2069")
                        }
                        append(" " + suffix)
                    },
                    style = small,
                    color = grey,
                    textAlign = TextAlign.Center
                )
            } else {
                // مثل سروش+: وسط‌چین، با فاصله‌ی کنار و فاصله‌ی خط بیشتر تا متن دو‌خطی و آرام بنشیند.
                Text(
                    text = stringResource(R.string.phone_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.weight(1f))

            if (!codeStep) {
                Box(Modifier.padding(horizontal = 16.dp)) { PhoneField(
                    country = country,
                    dial = dial,
                    editingDial = editingDial,
                    onEditDial = { editingDial = true },
                    onEditNumber = { editingDial = false },
                    number = number,
                    enabled = !busy,
                    onPickCountry = { picking = true },
                ) }
            } else {
                OtpBoxes(
                    code = code,
                    enabled = !busy,
                    isError = error != null,
                    onPaste = { pasted ->
                        code = pasted
                        if (error != null) viewModel.clearMessages()
                        if (pasted.length == OTP_LENGTH) verify(pasted)
                    }
                )
            }

            (localError ?: error)?.let { message ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(23.dp))

            if (!codeStep) {
                Button(
                    onClick = { askChannel() },
                    enabled = country != null && number.length >= 6 && !busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = if (darkSurface) Color(0xFF2A344A) else Color(0xFFD8D9DE),
                        disabledContentColor = Color.White
                    ),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.next),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                // مثل سروش+: «حریم خصوصی» و «قوانین هم‌گپ» آبی‌اند و متن وسط‌چین و دو‌خطی است.
                val linkBlue = if (darkSurface) Color(0xFF7DB4FF) else Color(0xFF1A6FE8)
                val termsBefore = stringResource(R.string.phone_terms_before)
                val termsPrivacy = stringResource(R.string.phone_terms_privacy)
                val termsAnd = stringResource(R.string.phone_terms_and)
                val termsRules = stringResource(R.string.phone_terms_rules)
                val termsAfter = stringResource(R.string.phone_terms_after)
                val termsText = buildAnnotatedString {
                    // فاصله‌ها در کد‌اند چون اندروید فاصله‌ی اول و آخر متن‌های strings.xml را حذف می‌کند.
                    append(termsBefore)
                    append(' ')
                    withLink(LinkAnnotation.Url("https://hamgap.online/privacy-policy", TextLinkStyles(SpanStyle(color = linkBlue)))) { append(termsPrivacy) }
                    append(' ')
                    append(termsAnd)
                    append(' ')
                    withLink(LinkAnnotation.Url("https://hamgap.online/terms", TextLinkStyles(SpanStyle(color = linkBlue)))) { append(termsRules) }
                    append(' ')
                    append(termsAfter)
                }
                Text(
                    text = termsText,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 28.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp)
                )
            } else {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else if (wait > 0) {
                        val seconds = stringResource(R.string.resend_seconds, persianDigits(wait.toString()))
                        val suffix = stringResource(R.string.resend_suffix)
                        val blue = MaterialTheme.colorScheme.primary
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = blue)) { append(seconds) }
                                append(" " + suffix)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        TextButton(onClick = { code = ""; send() }) {
                            Text(stringResource(R.string.resend_code))
                        }
                    }
                }
            }

            if (codeStep) {
                Spacer(Modifier.weight(1.2f))
                NumberPad(
                    enabled = !busy,
                    onDigit = { d ->
                        if (code.length < OTP_LENGTH) {
                            code += d.toString()
                            if (error != null) viewModel.clearMessages()
                            if (code.length == OTP_LENGTH) verify(code)
                        }
                    },
                    onDelete = { code = code.dropLast(1) },
                    onClear = { code = "" }
                )
                Spacer(Modifier.height(10.dp))
            } else {
                Spacer(Modifier.weight(0.45f))
                NumberPad(
                    enabled = !busy,
                    onDigit = { d ->
                        // صفر اول پذیرفته نمی‌شود.
                        if (editingDial) {
                            if (dial.length < 4 && !(dial.isEmpty() && d == 0)) dial += d.toString()
                            // اگر کد کامل و یکتا شد، خودکار به شماره می‌رود.
                            if (Countries.any { it.dial == dial } &&
                                Countries.none { it.dial != dial && it.dial.startsWith(dial) }
                            ) editingDial = false
                        } else if (number.length < 14 && !(number.isEmpty() && d == 0)) {
                            number += d.toString()
                        }
                        localError = null
                    },
                    onDelete = {
                        if (!editingDial && number.isEmpty()) editingDial = true
                        if (editingDial) dial = dial.dropLast(1) else number = number.dropLast(1)
                        localError = null
                    },
                    onClear = { if (editingDial) dial = "" else number = ""; localError = null }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (confirmEdit) {
        EditNumberCard(
            number = "+" + dial + " " + groupDigits(number),
            onYes = {
                confirmEdit = false
                code = ""
                viewModel.backToNumber()
            },
            onNo = { confirmEdit = false }
        )
    }

    if (choosing) {
        SendCodeCard(
            phoneLabel = "+" + dial + " " + groupDigits(number),
            busy = busy,
            onWhatsApp = { send() },
            onDismiss = { choosing = false }
        )
    }

    if (picking) {
        CountryPickerSheet(
            selected = country ?: DefaultCountry,
            onPick = {
                countryIso = it.iso
                dial = it.dial
                editingDial = false
                picking = false
            },
            onDismiss = { picking = false }
        )
    }
}

private fun persianDigits(s: String) =
    s.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

/** کادر شماره: پرچم و «+کد» سمت چپ و شماره بعد از آن؛ ورودی از کیبورد داخل صفحه می‌آید. */
@Composable
private fun PhoneField(
    country: Country?,
    dial: String,
    editingDial: Boolean,
    onEditDial: () -> Unit,
    onEditNumber: () -> Unit,
    number: String,
    enabled: Boolean,
    onPickCountry: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().height(46.dp)
                .clip(RoundedCornerShape(12.dp)).background(FieldBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.clickable(enabled = enabled, onClick = onPickCountry)
                    .padding(start = 10.dp, end = 8.dp).height(46.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                    Text(text = country?.flag.orEmpty(), fontSize = 22.sp)
                }
                Spacer(Modifier.width(10.dp))
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.country_code),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(Modifier.width(1.dp).height(18.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Row(
                modifier = Modifier.height(46.dp).clickable(enabled = enabled, onClick = onEditDial)
                    .padding(start = 12.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "+" + persianDigits(dial),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (editingDial) FieldCursor()
            }
            Row(
                modifier = Modifier.weight(1f).height(46.dp).clickable(enabled = enabled, onClick = onEditNumber)
                    .padding(start = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (number.isNotEmpty()) {
                    Text(
                        text = persianDigits(groupDigits(number)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                if (!editingDial) FieldCursor()
                if (number.isEmpty() && country != null) {
                    Text(
                        text = "--- --- ---",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FieldCursor() {
    Box(Modifier.width(2.dp).height(20.dp).background(MaterialTheme.colorScheme.primary))
}

private val PadLetters = listOf("+", "", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")

/** کیبورد اعداد داخل صفحه؛ چهار گوشه‌ی بیرونی گردتر است. با نگه‌داشتن پاک‌کن، همه پاک می‌شود. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberPad(enabled: Boolean, onDigit: (Int) -> Unit, onDelete: () -> Unit, onClear: () -> Unit) {
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(null, 0, -1))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { c, key ->
                        if (key == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val big = 22.dp
                            val small = 12.dp
                            val shape = RoundedCornerShape(
                                topStart = if (r == 0 && c == 0) big else small,
                                topEnd = if (r == 0 && c == 2) big else small,
                                bottomEnd = if (r == 3 && c == 2) big else small,
                                bottomStart = small
                            )
                            Row(
                                modifier = Modifier.weight(1f).height(44.dp).clip(shape).background(FieldBg)
                                    .combinedClickable(
                                        enabled = enabled,
                                        onClick = { if (key < 0) onDelete() else onDigit(key) },
                                        onLongClick = if (key < 0) onClear else null
                                    ),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (key < 0) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Backspace,
                                        contentDescription = "پاک کردن",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                } else {
                                    Text(
                                        text = persianDigits(key.toString()),
                                        fontSize = 22.sp,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = PadLetters[key],
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.width(44.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** خانه‌های کد؛ عدد از کیبورد داخل صفحه می‌آید و با نگه‌داشتن، کدِ کپی‌شده جای‌گذاری می‌شود. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OtpBoxes(code: String, enabled: Boolean, isError: Boolean, onPaste: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().combinedClickable(
                enabled = enabled,
                onClick = {},
                onLongClick = {
                    val digits = clipboard.getText()?.text.orEmpty()
                        .filter { it.isDigit() }.map { Character.digit(it, 10) }.joinToString("")
                    if (digits.length == OTP_LENGTH) onPaste(digits)
                }
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
        ) {
            repeat(OTP_LENGTH) { index ->
                val active = enabled && index == code.length
                val border = when {
                    isError -> MaterialTheme.colorScheme.error
                    active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                }
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .width(44.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FieldBg)
                        .border(BorderStroke(1.dp, border), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = code.getOrNull(index)?.let { persianDigits(it.toString()) }.orEmpty(),
                        style = TextStyle(fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryPickerSheet(
    selected: Country,
    onPick: (Country) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().removePrefix("+")
    val shown = remember(q) {
        if (q.isEmpty()) Countries
        else Countries.filter { it.name.contains(q) || it.dial.startsWith(q) || it.iso.equals(q, true) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        // ارتفاع ثابت: با دستگیره‌ی بالا حدود سه‌چهارم صفحه، و لیست داخل آن اسکرول می‌شود.
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.70f).navigationBarsPadding().imePadding()) {
            Text(
                text = stringResource(R.string.pick_country),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_country)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(shown, key = { it.iso }) { c ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(c) }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = c.flag, fontSize = 24.sp)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = c.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (c.iso == selected.iso) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "+" + c.dial,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/** کارت سفید گرد، مثل نمونه: عنوان، توضیح و دکمه‌ها زیر هم. */
@Composable
private fun CardFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp)) {
                content()
            }
        }
    }
}

/**
 * کارت «انتخاب نحوه تأیید کردن»: شیت پایینی با سه ردیف رادیویی، دقیقاً هم‌شکل نمونه.
 * فقط «دریافت از واتساپ» انتخاب‌شده و فعال است؛ «تماس بی‌پاسخ» و «دریافت پیامک» دیده
 * می‌شوند ولی مرده‌اند، چون هنوز راهی برایشان نداریم و نباید انتخاب شوند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SendCodeCard(
    phoneLabel: String,
    busy: Boolean,
    onWhatsApp: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.channel_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(18.dp))
            VerifyChoice(
                title = stringResource(R.string.channel_missed_call),
                subtitle = stringResource(R.string.channel_missed_call_hint, phoneLabel),
                selected = false,
                enabled = false,
                onClick = {}
            ) { tint ->
                Icon(
                    Icons.Outlined.CallMade,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            VerifyChoice(
                title = stringResource(R.string.channel_sms),
                subtitle = stringResource(R.string.channel_sms_hint, phoneLabel),
                selected = false,
                enabled = false,
                onClick = {}
            ) { tint ->
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            // تنها گزینه‌ی زنده؛ رادیوش از اول انتخاب‌شده است و «ادامه» همین را می‌فرستد.
            VerifyChoice(
                title = stringResource(R.string.channel_whatsapp),
                subtitle = stringResource(R.string.channel_whatsapp_hint, phoneLabel),
                selected = true,
                enabled = !busy,
                onClick = onWhatsApp
            ) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_whatsapp),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onWhatsApp,
                enabled = !busy,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.channel_continue),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}

/**
 * یک ردیف کارت تأیید: رادیو سمت چپ، عنوان و زیرنویس راست‌چین و آیکون سمت راست، مثل
 * نمونه. ردیف مرده کم‌رنگ است، به لمس جواب نمی‌دهد و رادیویش هم انتخاب نمی‌شود.
 */
@Composable
private fun VerifyChoice(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val titleColor = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
        .copy(alpha = if (enabled) 1f else 0.4f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // چیدمان راست‌به‌چپ است: آیکون اول یعنی سمت راست، رادیو آخر یعنی سمت چپ.
        Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            icon(hintColor)
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = hintColor
            )
        }
        Spacer(Modifier.width(12.dp))
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.outlineVariant,
                disabledSelectedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                disabledUnselectedColor = MaterialTheme.colorScheme.outlineVariant
            )
        )
    }
}

/** تأیید ویرایش شماره: «بله» به صفحه‌ی وارد کردن شماره برمی‌گردد، «نه» همین‌جا می‌ماند. */
@Composable
private fun EditNumberCard(number: String, onYes: () -> Unit, onNo: () -> Unit) {
    CardFrame(onNo) {
        Text(
            text = stringResource(R.string.edit_number_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = number,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.edit_number_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onYes,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(stringResource(R.string.yes), style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onNo, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.no))
        }
    }
}
