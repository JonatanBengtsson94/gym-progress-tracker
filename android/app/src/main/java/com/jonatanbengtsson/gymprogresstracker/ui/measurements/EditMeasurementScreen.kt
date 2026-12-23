package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.DiscardChangesDialog
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

/**
 * Edits or deletes the user's measurement [measurementId]. [onClose] is called once that's done, or when
 * it's left without saving.
 */
@Composable
fun EditMeasurementScreen(
    measurementId: Uuid,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditMeasurementViewModel = viewModel(factory = EditMeasurementViewModel.factory(measurementId))
) {
    LaunchedEffect(viewModel.uiState.isDone) {
        if (viewModel.uiState.isDone) onClose()
    }

    EditMeasurementContent(
        uiState = viewModel.uiState,
        onInputChange = viewModel::updateInput,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onClose = onClose,
        modifier = modifier
    )
}

@Composable
fun EditMeasurementContent(
    uiState: EditMeasurementUiState,
    onInputChange: (MeasurementType, String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = uiState.hasChanges) { confirmDiscard = true }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (uiState.hasChanges) confirmDiscard = true else onClose() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.edit_measurement_back)
                )
            }
            Text(
                text = stringResource(R.string.edit_measurement_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            if (!uiState.isLoading) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.edit_measurement_delete)
                    )
                }
            }
        }
        if (uiState.isLoading) return@Column
        uiState.measuredAt?.let { MeasuredOn(it) }
        MeasurementForm(
            uiState = uiState,
            saveText = stringResource(R.string.edit_measurement_save),
            onInputChange = onInputChange,
            onSave = onSave,
            modifier = Modifier.weight(1f)
        )
    }

    if (confirmDiscard) {
        DiscardChangesDialog(
            onConfirm = {
                confirmDiscard = false
                onClose()
            },
            onDismiss = { confirmDiscard = false }
        )
    }
    if (confirmDelete) {
        DeleteMeasurementDialog(
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun MeasuredOn(measuredAt: Instant) {
    val dateFormatter = remember {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withZone(ZoneId.systemDefault())
    }
    Text(
        text = dateFormatter.format(measuredAt),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp)
    )
}

/** Asks before deleting a measurement. */
@Composable
private fun DeleteMeasurementDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_measurement_title)) },
        text = { Text(stringResource(R.string.delete_measurement_text)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.delete_measurement_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.delete_measurement_cancel)) }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun EditMeasurementContentPreview() {
    GymProgressTrackerTheme {
        EditMeasurementContent(
            uiState = EditMeasurementUiState(
                measuredAt = Instant.parse("2026-10-09T06:30:00Z"),
                inputs = mapOf(
                    MeasurementType.Weight to "82,5",
                    MeasurementType.Shoulders to "120",
                    MeasurementType.LeftArm to "38.5",
                    MeasurementType.RightArm to "0"
                )
            ),
            onInputChange = { _, _ -> },
            onSave = {},
            onDelete = {},
            onClose = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun DeleteMeasurementDialogPreview() {
    GymProgressTrackerTheme {
        DeleteMeasurementDialog(onConfirm = {}, onDismiss = {})
    }
}
