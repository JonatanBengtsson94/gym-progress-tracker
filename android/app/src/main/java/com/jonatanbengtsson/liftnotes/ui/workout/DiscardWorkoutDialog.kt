package com.jonatanbengtsson.liftnotes.ui.workout

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.ui.ConfirmationDialog
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme

/** Asks before throwing away the workout in progress. */
@Composable
fun DiscardWorkoutDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmationDialog(
        title = stringResource(R.string.discard_workout_title),
        text = stringResource(R.string.discard_workout_text),
        confirmText = stringResource(R.string.discard_workout_confirm),
        dismissText = stringResource(R.string.discard_workout_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Preview(showBackground = true)
@Composable
fun DiscardWorkoutDialogPreview() {
    LiftnotesTheme {
        DiscardWorkoutDialog(onConfirm = {}, onDismiss = {})
    }
}
