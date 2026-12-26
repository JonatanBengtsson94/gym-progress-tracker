package com.jonatanbengtsson.gymprogresstracker.ui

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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/**
 * Asks for a name, starting from [initialName], which is selected if [replacesInitialName] so typing replaces
 * it. Typing something that [fits] says is too long is ignored. A blank name, or one [isTaken] says is in use,
 * can't be confirmed, and [takenMessage] is shown for the latter. [onConfirm] gets it trimmed.
 */
@Composable
internal fun NameDialog(
    title: String,
    confirmText: String,
    initialName: String,
    replacesInitialName: Boolean,
    capitalization: KeyboardCapitalization,
    fits: (String) -> Boolean,
    isTaken: (String) -> Boolean,
    takenMessage: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val selectionStart = if (replacesInitialName) 0 else initialName.length
        mutableStateOf(TextFieldValue(initialName, selection = TextRange(selectionStart, initialName.length)))
    }
    val focusRequester = remember { FocusRequester() }
    val name = value.text.trim()
    val taken = isTaken(name)
    val canConfirm = name.isNotEmpty() && !taken

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (fits(it.text)) value = it },
                modifier = Modifier.focusRequester(focusRequester),
                label = { Text(stringResource(R.string.name_label)) },
                supportingText = if (taken) {
                    { Text(takenMessage) }
                } else {
                    null
                },
                isError = taken,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(name) })
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = canConfirm) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.name_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun NameDialogPreview() {
    GymProgressTrackerTheme {
        NameDialog(
            title = "Create exercise",
            confirmText = "Create and add",
            initialName = "Zercher Squat",
            replacesInitialName = false,
            capitalization = KeyboardCapitalization.Words,
            fits = { true },
            isTaken = { false },
            takenMessage = "There's already an exercise with this name",
            onConfirm = {},
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun NameDialogTakenPreview() {
    GymProgressTrackerTheme {
        NameDialog(
            title = "Rename template",
            confirmText = "Save",
            initialName = "Leg day",
            replacesInitialName = true,
            capitalization = KeyboardCapitalization.Sentences,
            fits = { true },
            isTaken = { true },
            takenMessage = "You already have a template with this name",
            onConfirm = {},
            onDismiss = {}
        )
    }
}
