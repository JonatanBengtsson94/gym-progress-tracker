package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import com.jonatanbengtsson.gymprogresstracker.ui.workout.ExerciseSummary
import com.jonatanbengtsson.gymprogresstracker.ui.workout.formatElapsed
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

@Composable
fun HistoryScreen(
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory)
) {
    HistoryContent(uiState = viewModel.uiState, onWorkoutClick = onWorkoutClick, modifier = modifier)
}

@Composable
fun HistoryContent(
    uiState: HistoryUiState,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(text = stringResource(R.string.history_title), style = MaterialTheme.typography.headlineMedium)
        }
        if (uiState.workouts?.isEmpty() == true) {
            item {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // Keys must be saveable in instance state, which a Uuid isn't.
        itemsIndexed(uiState.workouts.orEmpty(), key = { _, workout -> workout.id.toString() }) { index, workout ->
            Column {
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                WorkoutRow(workout, onClick = { onWorkoutClick(workout.id) })
            }
        }
    }
}

/** The workout's name above the date it was completed, how long it took and a summary of its exercises. */
@Composable
private fun WorkoutRow(workout: CompletedWorkout, onClick: () -> Unit) {
    val dateFormatter = remember {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    }
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Text(text = workout.name, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(
                R.string.history_date_and_duration,
                dateFormatter.format(workout.completedAt),
                formatElapsed(Duration.between(workout.startedAt, workout.completedAt))
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ExerciseSummary(workout.exercises)
    }
}

@Preview(showBackground = true)
@Composable
fun HistoryContentPreview() {
    GymProgressTrackerTheme {
        HistoryContent(
            uiState = HistoryUiState(
                workouts = listOf(
                    CompletedWorkout(
                        id = Uuid.fromLongs(0, 2),
                        templateId = Uuid.fromLongs(0, 11),
                        name = "Leg Day",
                        startedAt = Instant.parse("2026-10-02T17:00:00Z"),
                        completedAt = Instant.parse("2026-10-02T17:48:30Z"),
                        exercises = emptyList()
                    ),
                    CompletedWorkout(
                        id = Uuid.fromLongs(0, 1),
                        templateId = Uuid.fromLongs(0, 10),
                        name = "Push Day",
                        startedAt = Instant.parse("2026-09-30T17:00:00Z"),
                        completedAt = Instant.parse("2026-09-30T18:05:00Z"),
                        exercises = listOf(
                            WorkoutExercise(Uuid.fromLongs(0, 20), "Bench Press", listOf(WorkoutSet(8, 60_000))),
                            WorkoutExercise(Uuid.fromLongs(0, 21), "Dips", listOf(WorkoutSet(12, 0)))
                        )
                    )
                )
            ),
            onWorkoutClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun HistoryContentEmptyPreview() {
    GymProgressTrackerTheme {
        HistoryContent(uiState = HistoryUiState(workouts = emptyList()), onWorkoutClick = {})
    }
}
