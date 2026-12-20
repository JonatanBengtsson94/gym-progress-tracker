package com.jonatanbengtsson.gymprogresstracker.ui.start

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
import com.jonatanbengtsson.gymprogresstracker.data.fitsTemplateName
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/**
 * Asks for a new name for the template named [name], with the name selected so typing replaces it.
 * Typing past the longest a template name can be is ignored. A blank name, or one [isTaken] says another
 * template has, can't be saved. [onConfirm] gets it trimmed.
 */
@Composable
fun RenameTemplateDialog(
    name: String,
    isTaken: (String) -> Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(name, selection = TextRange(0, name.length)))
    }
    val focusRequester = remember { FocusRequester() }
    val newName = value.text.trim()
    val taken = isTaken(newName)
    val canSave = newName.isNotEmpty() && !taken

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_template_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (fitsTemplateName(it.text)) value = it },
                modifier = Modifier.focusRequester(focusRequester),
                label = { Text(stringResource(R.string.rename_template_name)) },
                supportingText = if (taken) {
                    { Text(stringResource(R.string.rename_template_name_taken)) }
                } else {
                    null
                },
                isError = taken,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onConfirm(newName) })
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(newName) }, enabled = canSave) {
                Text(stringResource(R.string.rename_template_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rename_template_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun RenameTemplateDialogPreview() {
    GymProgressTrackerTheme {
        RenameTemplateDialog(name = "Push day", isTaken = { false }, onConfirm = {}, onDismiss = {})
    }
}

@Preview(showBackground = true)
@Composable
fun RenameTemplateDialogNameTakenPreview() {
    GymProgressTrackerTheme {
        RenameTemplateDialog(name = "Leg day", isTaken = { true }, onConfirm = {}, onDismiss = {})
    }
}
