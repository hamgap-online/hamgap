package online.hamgap.app.ui.auth

import androidx.compose.foundation.BorderStroke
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
    val country = Countries.firstOrNull { it.iso == countryIso } ?: DefaultCountry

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
        val problem = viewModel.phoneProblem(country.dial, number)
        localError = problem
        if (problem == null) choosing = true
    }
    // فعلاً تنها راه فعال همین است؛ پیامک و تلگرام در کارت مرده‌اند.
    val send = {
        choosing = false
        viewModel.sendCode(country.dial, number)
    }
    val verify = { entered: String ->
        focus.clearFocus()
        viewModel.verify(entered)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // بالای صفحه خالی می‌ماند تا لوگو و متن‌ها وسط بالا بنشینند.
            Spacer(Modifier.weight(0.9f))
            // لوگوی بدون پس‌زمینه؛ در تم روشن با آبی اصلی برند، در تم تیره با رنگ تأکید
            // تا روی زمینه‌ی تیره گم نشود.
            val darkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
            Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                colorFilter = if (darkSurface) ColorFilter.tint(MaterialTheme.colorScheme.primary) else null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(110.dp)
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(
                    if (codeStep) R.string.otp_title else R.string.phone_title
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            if (codeStep) {
                Text(
                    text = stringResource(R.string.otp_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                // شماره همیشه چپ‌به‌راست و با رنگ تأکید، مثل نمونه.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !busy) { confirmEdit = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.edit_number),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "+" + country.dial + " " + groupDigits(number),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                // مثل سروش+: وسط‌چین، با فاصله‌ی کنار و فاصله‌ی خط بیشتر تا متن دو‌خطی و آرام بنشیند.
                Text(
                    text = stringResource(R.string.phone_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 28.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            if (!codeStep) {
                PhoneField(
                    country = country,
                    number = number,
                    enabled = !busy,
                    onPickCountry = { picking = true },
                    onNumber = {
                        number = it
                        localError = null
                    },
                    onDone = { if (number.isNotBlank()) askChannel() }
                )
            } else {
                OtpBoxes(
                    code = code,
                    enabled = !busy,
                    isError = error != null,
                    resetKey = rejected,
                    onCode = { typed ->
                        code = typed
                        // با اولین رقم تازه، پیام و کادر قرمز برداشته می‌شود.
                        if (typed.isNotEmpty() && error != null) viewModel.clearMessages()
                        if (typed.length == OTP_LENGTH) verify(typed)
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

            Spacer(Modifier.height(16.dp))

            if (!codeStep) {
                Button(
                    onClick = { askChannel() },
                    enabled = number.length >= 6 && !busy,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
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
                Spacer(Modifier.height(20.dp))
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
                    withStyle(SpanStyle(color = linkBlue)) { append(termsPrivacy) }
                    append(' ')
                    append(termsAnd)
                    append(' ')
                    withStyle(SpanStyle(color = linkBlue)) { append(termsRules) }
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (wait > 0) {
                        Text(
                            text = stringResource(R.string.resend_in, wait),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!busy && wait == 0) {
                    TextButton(onClick = { code = ""; send() }) {
                        Text(stringResource(R.string.resend_code))
                    }
                }
            }

            Spacer(Modifier.weight(if (codeStep) 2.4f else 1.2f))
        }
    }

    if (confirmEdit) {
        EditNumberCard(
            number = "+" + country.dial + " " + groupDigits(number),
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
            phoneLabel = "+" + country.dial + " " + groupDigits(number),
            busy = busy,
            onWhatsApp = { send() },
            onDismiss = { choosing = false }
        )
    }

    if (picking) {
        CountryPickerSheet(
            selected = country,
            onPick = {
                countryIso = it.iso
                picking = false
            },
            onDismiss = { picking = false }
        )
    }
}

/**
 * کادر شماره: پرچم و فلش لیست و «+کد» سمت چپ، شماره سمت راستِ آن. کل کادر چپ‌به‌راست
 * چیده می‌شود تا هم‌شکل نمونه باشد، حتی وقتی بقیه‌ی صفحه راست‌به‌چپ است.
 */
@Composable
private fun PhoneField(
    country: Country,
    number: String,
    enabled: Boolean,
    onPickCountry: () -> Unit,
    onNumber: (String) -> Unit,
    onDone: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(FieldBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clickable(enabled = enabled, onClick = onPickCountry)
                    .padding(start = 14.dp, end = 8.dp)
                    .height(58.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = country.flag, fontSize = 24.sp)
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.country_code),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            Text(
                text = "+" + country.dial,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 14.dp, end = 10.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (number.isEmpty()) {
                    Text(
                        text = "--- --- ---",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    )
                }
                BasicTextField(
                    value = number,
                    onValueChange = { typed ->
                        // صفر اول را همان‌جا می‌اندازیم، مثل «بدون صفر اول» در نسخه‌ی قبل.
                        val digits = typed.filter { it in '0'..'9' }.take(14)
                        onNumber(if (digits.startsWith("0")) digits.trimStart('0') else digits)
                    },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    visualTransformation = PhoneGroupTransformation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
        }
    }
}

/** شش خانه‌ی گرد برای کد؛ یک فیلد نامرئی ورودی را می‌گیرد تا چسباندن و کدِ خودکار کار کند. */
@Composable
private fun OtpBoxes(
    code: String,
    enabled: Boolean,
    isError: Boolean,
    resetKey: Int,
    onCode: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // بعد از خالی شدن خانه‌ها فوکوس و کیبورد برمی‌گردد تا کاربر بی‌درنگ دوباره بنویسد.
    LaunchedEffect(resetKey, enabled) {
        if (resetKey > 0 && enabled) focusRequester.requestFocus()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value = code,
            onValueChange = { typed -> onCode(typed.filter { it in '0'..'9' }.take(OTP_LENGTH)) },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.focusRequester(focusRequester),
            decorationBox = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    repeat(OTP_LENGTH) { index ->
                        val char = code.getOrNull(index)
                        val active = enabled && index == code.length.coerceAtMost(OTP_LENGTH - 1)
                        val border = when {
                            isError -> MaterialTheme.colorScheme.error
                            active -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(FieldBg)
                                .border(
                                    BorderStroke(if (active) 1.5.dp else 1.dp, border),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable(enabled = enabled) { focusRequester.requestFocus() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = char?.toString().orEmpty(),
                                style = TextStyle(
                                    fontSize = 24.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            )
                        }
                    }
                }
            }
        )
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
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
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
