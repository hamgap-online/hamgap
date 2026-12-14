package online.hamgap.app.ui.search

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import online.hamgap.app.R

/**
 * "New contact" sheet. The person is found by the exact number they signed in with, so there
 * is no address to type and no mailbox step: the number is all the app knows about anybody.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContactSheet(
    onDismiss: () -> Unit,
    onOpenChat: (String, String) -> Unit,
    viewModel: AddContactViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var countryCode by rememberSaveable { mutableStateOf("93") }
    var number by rememberSaveable { mutableStateOf("") }
    val working = state is AddContactViewModel.State.Working
    val focus = LocalFocusManager.current

    LaunchedEffect(state) {
        (state as? AddContactViewModel.State.Done)?.let {
            viewModel.reset()
            onOpenChat(it.chatId, it.peerUid)
        }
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
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = countryCode,
                    onValueChange = { typed ->
                        countryCode = typed.filter { it in '0'..'9' }.take(4)
                    },
                    label = { Text(stringResource(R.string.country_code)) },
                    singleLine = true,
                    enabled = !working,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.width(104.dp)
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { typed ->
                        number = typed.filter { it in '0'..'9' }.take(14)
                    },
                    label = { Text(stringResource(R.string.phone_number)) },
                    placeholder = { Text(stringResource(R.string.phone_hint)) },
                    singleLine = true,
                    enabled = !working,
                    isError = state is AddContactViewModel.State.Failed,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = {
                        focus.clearFocus()
                        viewModel.submit(countryCode, number)
                    }),
                    modifier = Modifier.weight(1f)
                )
            }

            val failed = state as? AddContactViewModel.State.Failed
            if (failed != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = failed.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.contact_phone_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    focus.clearFocus()
                    viewModel.submit(countryCode, number)
                },
                enabled = number.isNotBlank() && !working,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                if (working) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(R.string.find_contact))
                }
            }
        }
    }
}
