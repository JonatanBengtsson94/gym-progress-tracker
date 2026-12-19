package com.jonatanbengtsson.gymprogresstracker.ui.history

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import com.jonatanbengtsson.gymprogresstracker.ui.workout.formatElapsed
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import kotlin.uuid.Uuid

/** The workout [workoutId] of the friend [friendId], or the user's own if it's null. */
@Composable
fun WorkoutDetailsScreen(
    workoutId: Uuid,
    friendId: Int?,
    onBack: () -> Unit,
    onExerciseClick: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorkoutDetailsViewModel = viewModel(factory = WorkoutDetailsViewModel.factory(workoutId, friendId))
) {
    WorkoutDetailsContent(
        uiState = viewModel.uiState,
        onBack = onBack,
        onExerciseClick = onExerciseClick,
        modifier = modifier
    )
}

@Composable
fun WorkoutDetailsContent(
    uiState: WorkoutDetailsUiState,
    onBack: () -> Unit,
    onExerciseClick: (exerciseId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.workout_details_back)
            )
        }
        val workout = uiState.workout ?: return@Column
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { WorkoutSummary(workout) }
            if (workout.exercises.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.workout_details_no_exercises),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(workout.exercises) { exercise ->
                ExerciseCard(exercise, onNameClick = { onExerciseClick(exercise.exerciseId) })
            }
        }
    }
}

/** The workout's name above its date, when it started and ended, and how long it took. */
@Composable
private fun WorkoutSummary(workout: CompletedWorkout) {
    val context = LocalContext.current
    val dateFormatter = remember {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withZone(ZoneId.systemDefault())
    }
    // Follows the device's 12 or 24-hour setting, which DateTimeFormatter doesn't.
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = workout.name, style = MaterialTheme.typography.headlineMedium)
        Text(
            text = dateFormatter.format(workout.completedAt),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(
                R.string.workout_details_time,
                timeFormat.format(Date.from(workout.startedAt)),
                timeFormat.format(Date.from(workout.completedAt)),
                formatElapsed(Duration.between(workout.startedAt, workout.completedAt))
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The exercise's name, which opens its history when tapped, above a table of its sets. */
@Composable
private fun ExerciseCard(exercise: WorkoutExercise, onNameClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.workout_open_exercise_history), onClick = onNameClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = exercise.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SetTable(exercise.sets, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
    }
}

@Preview(showBackground = true)
@Composable
fun WorkoutDetailsContentPreview() {
    GymProgressTrackerTheme {
        WorkoutDetailsContent(
            uiState = WorkoutDetailsUiState(
                workout = CompletedWorkout(
                    id = Uuid.fromLongs(0, 1),
                    templateId = Uuid.fromLongs(0, 10),
                    name = "Push Day",
                    startedAt = Instant.parse("2026-09-30T17:00:00Z"),
                    completedAt = Instant.parse("2026-09-30T18:05:00Z"),
                    exercises = listOf(
                        WorkoutExercise(
                            Uuid.fromLongs(0, 20),
                            "Bench Press",
                            listOf(WorkoutSet(reps = 8, weightGrams = 60_000), WorkoutSet(reps = 6, weightGrams = 62_500))
                        ),
                        WorkoutExercise(Uuid.fromLongs(0, 21), "Dips", listOf(WorkoutSet(reps = 12, weightGrams = 0)))
                    )
                )
            ),
            onBack = {},
            onExerciseClick = {}
        )
    }
}
