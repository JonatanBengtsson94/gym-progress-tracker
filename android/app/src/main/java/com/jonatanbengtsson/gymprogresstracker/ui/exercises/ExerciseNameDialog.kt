package com.jonatanbengtsson.gymprogresstracker.ui.exercises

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
import com.jonatanbengtsson.gymprogresstracker.data.MAX_EXERCISE_NAME_LENGTH
import com.jonatanbengtsson.gymprogresstracker.data.fitsExerciseName
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/**
 * Asks for the name of one of the user's own exercises, starting from [initialName], cut to the longest an exercise name
 * can be. Typing past that is ignored. A blank name, or one [isTaken] says another exercise has, can't be
 * used. [onConfirm] gets it trimmed.
 */
@Composable
fun ExerciseNameDialog(
    title: String,
    confirmText: String,
    initialName: String,
    isTaken: (String) -> Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val startName = initialName.take(MAX_EXERCISE_NAME_LENGTH)
        mutableStateOf(TextFieldValue(startName, selection = TextRange(startName.length)))
    }
    val focusRequester = remember { FocusRequester() }
    val name = value.text.trim()
    val taken = isTaken(name)
    val canSave = name.isNotEmpty() && !taken

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { if (fitsExerciseName(it.text)) value = it },
                modifier = Modifier.focusRequester(focusRequester),
                label = { Text(stringResource(R.string.exercise_name)) },
                supportingText = if (taken) {
                    { Text(stringResource(R.string.exercise_name_taken)) }
                } else {
                    null
                },
                isError = taken,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onConfirm(name) })
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = canSave) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.exercise_name_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun ExerciseNameDialogPreview() {
    GymProgressTrackerTheme {
        ExerciseNameDialog(
            title = "Create exercise",
            confirmText = "Create and add",
            initialName = "Zercher Squat",
            isTaken = { false },
            onConfirm = {},
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ExerciseNameDialogNameTakenPreview() {
    GymProgressTrackerTheme {
        ExerciseNameDialog(
            title = "Rename exercise",
            confirmText = "Save",
            initialName = "Squat (Barbell)",
            isTaken = { true },
            onConfirm = {},
            onDismiss = {}
        )
    }
}
