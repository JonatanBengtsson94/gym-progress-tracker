package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

@Composable
fun ExerciseHistoryScreen(
    exerciseId: Uuid,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExerciseHistoryViewModel = viewModel(factory = ExerciseHistoryViewModel.factory(exerciseId))
) {
    ExerciseHistoryContent(uiState = viewModel.uiState, onBack = onBack, modifier = modifier)
}

@Composable
fun ExerciseHistoryContent(uiState: ExerciseHistoryUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.exercise_history_back)
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text(text = uiState.exerciseName, style = MaterialTheme.typography.headlineMedium) }
            if (uiState.performances?.isEmpty() == true) {
                item {
                    Text(
                        text = stringResource(R.string.exercise_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(uiState.performances.orEmpty()) { PerformanceCard(it) }
        }
    }
}

/** The workout's name and date above the sets of the exercise in it. */
@Composable
private fun PerformanceCard(performance: ExercisePerformance) {
    val dateFormatter = remember {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = performance.workoutName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = dateFormatter.format(performance.completedAt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SetTable(performance.sets, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ExerciseHistoryContentPreview() {
    GymProgressTrackerTheme {
        ExerciseHistoryContent(
            uiState = ExerciseHistoryUiState(
                exerciseName = "Bench Press",
                performances = listOf(
                    ExercisePerformance(
                        workoutId = Uuid.fromLongs(0, 2),
                        workoutName = "Push Day",
                        completedAt = Instant.parse("2026-10-07T18:05:00Z"),
                        sets = listOf(WorkoutSet(reps = 8, weightGrams = 62_500), WorkoutSet(reps = 6, weightGrams = 65_000))
                    ),
                    ExercisePerformance(
                        workoutId = Uuid.fromLongs(0, 1),
                        workoutName = "Push Day",
                        completedAt = Instant.parse("2026-09-30T18:05:00Z"),
                        sets = listOf(WorkoutSet(reps = 8, weightGrams = 60_000))
                    )
                )
            ),
            onBack = {}
        )
    }
}
