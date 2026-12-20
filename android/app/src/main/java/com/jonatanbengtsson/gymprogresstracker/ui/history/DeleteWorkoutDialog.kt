package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/** Asks before deleting the completed workout named [name]. */
@Composable
fun DeleteWorkoutDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_workout_title, name)) },
        text = { Text(stringResource(R.string.delete_workout_text)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.delete_workout_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.delete_workout_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun DeleteWorkoutDialogPreview() {
    GymProgressTrackerTheme {
        DeleteWorkoutDialog(name = "Push Day", onConfirm = {}, onDismiss = {})
    }
}
