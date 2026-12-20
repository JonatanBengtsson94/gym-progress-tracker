package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/** Asks for the username of someone to be friends with. [onSend] gets it trimmed. */
@Composable
fun AddFriendDialog(uiState: AddFriendUiState, onSend: (username: String) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val username = value.trim()
    val canSend = username.isNotEmpty() && !uiState.isSending

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_friend_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.focusRequester(focusRequester),
                label = { Text(stringResource(R.string.add_friend_username)) },
                supportingText = {
                    Text(stringResource(uiState.errorMessage ?: R.string.add_friend_explanation))
                },
                isError = uiState.errorMessage != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend(username) })
            )
        },
        confirmButton = {
            TextButton(onClick = { onSend(username) }, enabled = canSend) {
                Text(stringResource(R.string.add_friend_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.add_friend_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun AddFriendDialogPreview() {
    GymProgressTrackerTheme {
        AddFriendDialog(uiState = AddFriendUiState(), onSend = {}, onDismiss = {})
    }
}

@Preview(showBackground = true)
@Composable
fun AddFriendDialogErrorPreview() {
    GymProgressTrackerTheme {
        AddFriendDialog(
            uiState = AddFriendUiState(errorMessage = R.string.add_friend_error_unknown_user),
            onSend = {},
            onDismiss = {}
        )
    }
}
