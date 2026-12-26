package com.jonatanbengtsson.gymprogresstracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/** Asks before leaving a screen without saving the changes made on it. */
@Composable
internal fun DiscardChangesDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmationDialog(
        title = stringResource(R.string.discard_changes_title),
        text = stringResource(R.string.discard_changes_text),
        confirmText = stringResource(R.string.discard_changes_confirm),
        dismissText = stringResource(R.string.discard_changes_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Preview(showBackground = true)
@Composable
fun DiscardChangesDialogPreview() {
    GymProgressTrackerTheme {
        DiscardChangesDialog(onConfirm = {}, onDismiss = {})
    }
}
