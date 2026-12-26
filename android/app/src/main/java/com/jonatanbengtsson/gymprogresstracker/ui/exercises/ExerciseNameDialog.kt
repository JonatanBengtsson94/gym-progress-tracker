package com.jonatanbengtsson.gymprogresstracker.ui.exercises

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.MAX_EXERCISE_NAME_LENGTH
import com.jonatanbengtsson.gymprogresstracker.data.fitsExerciseName
import com.jonatanbengtsson.gymprogresstracker.ui.NameDialog

/**
 * Asks for the name of one of the user's own exercises, starting from [initialName], cut to the longest an
 * exercise name can be. It's selected if [replacesInitialName]. A name [isTaken] says another exercise has
 * can't be used.
 */
@Composable
fun ExerciseNameDialog(
    title: String,
    confirmText: String,
    initialName: String,
    replacesInitialName: Boolean,
    isTaken: (String) -> Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    NameDialog(
        title = title,
        confirmText = confirmText,
        initialName = initialName.take(MAX_EXERCISE_NAME_LENGTH),
        replacesInitialName = replacesInitialName,
        capitalization = KeyboardCapitalization.Words,
        fits = ::fitsExerciseName,
        isTaken = isTaken,
        takenMessage = stringResource(R.string.exercise_name_taken),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
