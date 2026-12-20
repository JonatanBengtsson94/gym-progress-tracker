package com.jonatanbengtsson.gymprogresstracker.ui.workout

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.SetEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExerciseEntry
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import kotlin.uuid.Uuid

/** Edits the user's completed workout [workoutId]. [onClose] is called once it's saved, or left without saving. */
@Composable
fun EditWorkoutScreen(
    workoutId: Uuid,
    onClose: () -> Unit,
    onExerciseClick: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditWorkoutViewModel = viewModel(factory = EditWorkoutViewModel.factory(workoutId))
) {
    LaunchedEffect(viewModel.uiState.isSaved) {
        if (viewModel.uiState.isSaved) onClose()
    }

    EditWorkoutContent(
        uiState = viewModel.uiState,
        onStartTimeChange = viewModel::updateStartTime,
        onEndTimeChange = viewModel::updateEndTime,
        onExerciseSelected = viewModel::addExercise,
        onCreateExercise = viewModel::createExercise,
        onRemoveExercise = viewModel::removeExercise,
        onAddSet = viewModel::addSet,
        onRemoveSet = viewModel::removeSet,
        onWeightChange = viewModel::updateWeight,
        onRepsChange = viewModel::updateReps,
        onSave = viewModel::save,
        onClose = onClose,
        onExerciseClick = onExerciseClick,
        modifier = modifier
    )
}

@Composable
fun EditWorkoutContent(
    uiState: EditWorkoutUiState,
    onStartTimeChange: (LocalTime) -> Unit,
    onEndTimeChange: (LocalTime) -> Unit,
    onExerciseSelected: (Exercise) -> Unit,
    onCreateExercise: (name: String) -> Unit,
    onRemoveExercise: (exerciseId: Uuid) -> Unit,
    onAddSet: (exerciseId: Uuid) -> Unit,
    onRemoveSet: (exerciseId: Uuid, setIndex: Int) -> Unit,
    onWeightChange: (exerciseId: Uuid, setIndex: Int, weightKg: String) -> Unit,
    onRepsChange: (exerciseId: Uuid, setIndex: Int, reps: String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onExerciseClick: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var showExercisePicker by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    if (showExercisePicker) {
        // Added after the navigation's back handling, so system back closes the picker before the screen.
        BackHandler { showExercisePicker = false }
        ExercisePicker(
            // The user's own exercises aren't marked as such, so they can't be renamed or deleted from here.
            // Deleting one that's only on the device would leave the edited workout with an unknown exercise.
            uiState = WorkoutUiState(workoutExercises = uiState.workoutExercises, exercises = uiState.exercises),
            onExerciseSelected = {
                showExercisePicker = false
                onExerciseSelected(it)
            },
            onCreateExercise = {
                showExercisePicker = false
                onCreateExercise(it)
            },
            onRenameExercise = { _, _ -> },
            onDeleteExercise = {},
            onBack = { showExercisePicker = false },
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = uiState.hasChanges) { confirmDiscard = true }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (uiState.hasChanges) confirmDiscard = true else onClose() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.edit_workout_back)
                )
            }
            Text(text = stringResource(R.string.edit_workout_title), style = MaterialTheme.typography.titleLarge)
        }
        if (uiState.isLoading) return@Column
        LazyColumn(
            modifier = Modifier.weight(1f).imePadding(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text(text = uiState.name, style = MaterialTheme.typography.headlineMedium) }
            if (uiState.startedAt != null && uiState.completedAt != null) {
                item { WorkoutTimes(uiState.startedAt, uiState.completedAt, onStartTimeChange, onEndTimeChange) }
            }
            // Keys must be saveable in instance state, which a Uuid isn't.
            items(uiState.workoutExercises, key = { it.exercise.id.toString() }) { entry ->
                val exerciseId = entry.exercise.id
                WorkoutExerciseCard(
                    entry = entry,
                    onNameClick = { onExerciseClick(exerciseId) },
                    onRemove = { onRemoveExercise(exerciseId) },
                    onAddSet = { onAddSet(exerciseId) },
                    onRemoveSet = { onRemoveSet(exerciseId, it) },
                    onToggleCompleted = null,
                    onWeightChange = { setIndex, weightKg -> onWeightChange(exerciseId, setIndex, weightKg) },
                    onRepsChange = { setIndex, reps -> onRepsChange(exerciseId, setIndex, reps) }
                )
            }
            item {
                OutlinedButton(onClick = { showExercisePicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.workout_add_exercise))
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSave, enabled = !uiState.isSaving, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.edit_workout_save))
                    }
                    uiState.saveErrorMessage?.let {
                        Text(
                            text = stringResource(it),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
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
}

/** When the workout started and ended, each of which can be tapped to change it, above how long it took. */
@Composable
private fun WorkoutTimes(
    startedAt: Instant,
    completedAt: Instant,
    onStartTimeChange: (LocalTime) -> Unit,
    onEndTimeChange: (LocalTime) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeButton(stringResource(R.string.edit_workout_start), startedAt, onStartTimeChange, Modifier.weight(1f))
            TimeButton(stringResource(R.string.edit_workout_end), completedAt, onEndTimeChange, Modifier.weight(1f))
        }
        if (completedAt >= startedAt) {
            Text(
                text = stringResource(R.string.edit_workout_duration, formatElapsed(Duration.between(startedAt, completedAt))),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Shows [label] above the time of [instant], and picks another time when tapped. */
@Composable
private fun TimeButton(label: String, instant: Instant, onTimeChange: (LocalTime) -> Unit, modifier: Modifier) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    // Follows the device's 12 or 24-hour setting, which DateTimeFormatter doesn't.
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }

    OutlinedButton(onClick = { showPicker = true }, modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = timeFormat.format(Date.from(instant)), style = MaterialTheme.typography.titleMedium)
        }
    }

    if (showPicker) {
        PickTimeDialog(
            title = label,
            initialTime = instant.atZone(ZoneId.systemDefault()).toLocalTime(),
            onConfirm = {
                showPicker = false
                onTimeChange(it)
            },
            onDismiss = { showPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickTimeDialog(title: String, initialTime: LocalTime, onConfirm: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initialTime.hour, initialMinute = initialTime.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.pick_time_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pick_time_cancel)) }
        }
    )
}

/** Asks before leaving a workout without saving the changes to it. */
@Composable
private fun DiscardChangesDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.discard_changes_title)) },
        text = { Text(stringResource(R.string.discard_changes_text)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.discard_changes_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.discard_changes_cancel)) }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun EditWorkoutContentPreview() {
    GymProgressTrackerTheme {
        EditWorkoutContent(
            uiState = EditWorkoutUiState(
                name = "Push Day",
                startedAt = Instant.parse("2026-09-30T17:00:00Z"),
                completedAt = Instant.parse("2026-09-30T20:05:00Z"),
                workoutExercises = listOf(
                    WorkoutExerciseEntry(
                        exercise = Exercise(Uuid.fromLongs(0, 1), "Bench Press (Barbell)"),
                        sets = listOf(SetEntry(weightKg = "60", reps = "8"), SetEntry(weightKg = "62.5", reps = "", id = 1))
                    ),
                    WorkoutExerciseEntry(
                        exercise = Exercise(Uuid.fromLongs(0, 2), "Dips"),
                        sets = listOf(SetEntry(reps = "12"))
                    )
                ),
                saveErrorMessage = R.string.edit_workout_error_reps
            ),
            onStartTimeChange = {},
            onEndTimeChange = {},
            onExerciseSelected = {},
            onCreateExercise = {},
            onRemoveExercise = {},
            onAddSet = {},
            onRemoveSet = { _, _ -> },
            onWeightChange = { _, _, _ -> },
            onRepsChange = { _, _, _ -> },
            onSave = {},
            onClose = {},
            onExerciseClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PickTimeDialogPreview() {
    GymProgressTrackerTheme {
        PickTimeDialog(title = "End", initialTime = LocalTime.of(18, 5), onConfirm = {}, onDismiss = {})
    }
}

@Preview(showBackground = true)
@Composable
fun DiscardChangesDialogPreview() {
    GymProgressTrackerTheme {
        DiscardChangesDialog(onConfirm = {}, onDismiss = {})
    }
}
