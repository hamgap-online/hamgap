package online.hamgap.app.ui.search

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.ServiceLocator
import online.hamgap.app.ui.auth.Countries
import online.hamgap.app.ui.auth.Country
import online.hamgap.app.ui.auth.DefaultCountry
import online.hamgap.app.ui.profile.ProfileQrDialog
import online.hamgap.app.util.PhoneBook

/**
 * «مخاطب جدید»، به سبک تلگرام: نام (الزامی)، نام خانوادگی (اختیاری)، شماره با پرچم و کد
 * کشور در سمت چپِ کادر، تیک همگام‌سازی با دفترچه‌ی گوشی، میان‌بُر کد QR و دکمه‌ی
 * «ایجاد مخاطب».
 *
 * پیدا کردن مخاطب با همان شماره‌ای است که در هم‌گپ ثبت شده، پس آدرس یا ایمیلی لازم نیست.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContactSheet(
    onDismiss: () -> Unit,
    onOpenChat: (String, String) -> Unit,
    viewModel: AddContactViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val myCard by viewModel.myCard.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var countryIso by rememberSaveable { mutableStateOf(DefaultCountry.iso) }
    var number by rememberSaveable { mutableStateOf("") }
    var syncPhone by rememberSaveable { mutableStateOf(false) }
    var showCountries by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var triedSubmit by remember { mutableStateOf(false) }

    val country = Countries.firstOrNull { it.iso == countryIso } ?: DefaultCountry
    val working = state is AddContactViewModel.State.Working
    val failed = state as? AddContactViewModel.State.Failed
    val nameError = triedSubmit && name.isBlank()

    val askContacts = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        syncPhone = granted
        if (!granted) {
            notice = "بدون اجازه‌ی مخاطبین نمی‌توانم این شماره را در دفترچه‌ی گوشی ذخیره کنم."
        }
    }

    LaunchedEffect(state) {
        (state as? AddContactViewModel.State.Done)?.let {
            viewModel.reset()
            onOpenChat(it.chatId, it.peerUid)
        }
    }

    fun create() {
        triedSubmit = true
        focus.clearFocus()
        if (name.isBlank()) return
        if (syncPhone) {
            val full = viewModel.fullName(name, lastName)
            val phone = "+" + country.dial + number.filter { it.isDigit() }
            scope.launch {
                PhoneBook.save(context, full, phone).onFailure {
                    notice = "ذخیره در دفترچه‌ی گوشی انجام نشد."
                }
            }
        }
        viewModel.submit(name, lastName, country.dial, number)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.new_contact),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.contact_name)) },
                singleLine = true,
                enabled = !working,
                isError = nameError,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it.take(40) },
                label = { Text(stringResource(R.string.contact_last_name)) },
                singleLine = true,
                enabled = !working,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))

            PhoneField(
                country = country,
                number = number,
                enabled = !working,
                isError = failed != null,
                onNumberChange = { number = it },
                onPickCountry = { showCountries = true }
            )

            if (nameError) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.contact_name_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (failed != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = failed.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !working) {
                        if (syncPhone) {
                            syncPhone = false
                        } else {
                            askContacts.launch(Manifest.permission.WRITE_CONTACTS)
                        }
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = syncPhone,
                    onCheckedChange = { wanted ->
                        if (wanted) {
                            askContacts.launch(Manifest.permission.WRITE_CONTACTS)
                        } else {
                            syncPhone = false
                        }
                    },
                    enabled = !working
                )
                Text(
                    text = stringResource(R.string.contact_sync_phone),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !working) { showQr = true }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.contact_add_via_qr),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            notice?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { create() },
                enabled = !working,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (working) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(R.string.create_contact))
                }
            }
        }
    }

    if (showCountries) {
        CountryPicker(
            selected = country,
            onPick = {
                countryIso = it.iso
                showCountries = false
            },
            onDismiss = { showCountries = false }
        )
    }

    if (showQr) {
        ProfileQrDialog(
            name = myCard?.displayName.orEmpty(),
            username = myCard?.username.orEmpty(),
            phone = ServiceLocator.authRepository.currentPhone,
            onDismiss = { showQr = false }
        )
    }
}

/**
 * کادر شماره به سبک تلگرام: پرچم و کد کشور سمت چپ، شماره سمت راستش.
 *
 * ردیف داخل خودش چپ‌به‌راست چیده می‌شود تا در صفحه‌ی راست‌به‌چپ هم پرچم و کد جای ثابت
 * خودشان (سمت چپ) بمانند و شماره بعد از آن‌ها بیاید.
 */
@Composable
private fun PhoneField(
    country: Country,
    number: String,
    enabled: Boolean,
    isError: Boolean,
    onNumberChange: (String) -> Unit,
    onPickCountry: () -> Unit
) {
    val borderColor = if (isError) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clickable(enabled = enabled, onClick = onPickCountry)
                        .padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(text = country.flag, fontSize = 20.sp)
                    Text(
                        text = "+" + country.dial,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = stringResource(R.string.pick_country),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                BasicTextField(
                    value = number,
                    onValueChange = { typed ->
                        onNumberChange(typed.filter { it.isDigit() }.take(14))
                    },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Start
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            // به‌جای راهنمای «بدون صفر اول»، قالب شماره‌ی همان کشور با
                            // رقم‌های صفر نشان داده می‌شود؛ خودِ ارسال صفرها را حذف می‌کند.
                            if (number.isEmpty() && country.placeholder.isNotBlank()) {
                                Text(
                                    text = country.placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            inner()
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryPicker(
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
