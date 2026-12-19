package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.annotation.StringRes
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
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import com.jonatanbengtsson.gymprogresstracker.ui.workout.SetColumnHeader
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

private enum class ExerciseHistoryTab(@StringRes val title: Int) {
    History(R.string.exercise_history_tab_history),
    Records(R.string.exercise_history_tab_records)
}

/** The exercise [exerciseId] in the workouts of the friend [friendId], or the user's own if it's null. */
@Composable
fun ExerciseHistoryScreen(
    exerciseId: Uuid,
    friendId: Int?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExerciseHistoryViewModel = viewModel(factory = ExerciseHistoryViewModel.factory(exerciseId, friendId))
) {
    ExerciseHistoryContent(uiState = viewModel.uiState, onBack = onBack, modifier = modifier)
}

@Composable
fun ExerciseHistoryContent(uiState: ExerciseHistoryUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var selectedTab by rememberSaveable { mutableStateOf(ExerciseHistoryTab.History) }

    Column(modifier = modifier.fillMaxSize()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.exercise_history_back)
            )
        }
        Text(
            text = uiState.exerciseName,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
        )
        PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
            ExerciseHistoryTab.entries.forEach { tab ->
                Tab(
                    selected = tab == selectedTab,
                    onClick = { selectedTab = tab },
                    text = { Text(stringResource(tab.title)) }
                )
            }
        }
        if (uiState.performances?.isEmpty() == true) {
            Text(
                text = stringResource(R.string.exercise_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
            )
        } else {
            when (selectedTab) {
                ExerciseHistoryTab.History -> PerformanceList(uiState.performances.orEmpty(), Modifier.weight(1f))
                ExerciseHistoryTab.Records -> RecordList(uiState.records, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PerformanceList(performances: List<ExercisePerformance>, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(performances) { PerformanceCard(it) }
    }
}

/** The heaviest weight for each number of reps and the date it was first lifted, below column headers. */
@Composable
private fun RecordList(records: List<RepRecord>, modifier: Modifier) {
    val dateFormatter = rememberDateFormatter()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (records.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetColumnHeader(stringResource(R.string.workout_set_reps), Modifier.weight(1f))
                    SetColumnHeader(stringResource(R.string.workout_set_weight), Modifier.weight(1f))
                    SetColumnHeader(stringResource(R.string.exercise_history_record_date), Modifier.weight(2f))
                }
            }
        }
        items(records) { record ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SetValue("${record.reps}", Modifier.weight(1f))
                SetValue(record.set.weightKg, Modifier.weight(1f))
                SetValue(dateFormatter.format(record.achievedAt), Modifier.weight(2f))
            }
        }
    }
}

/** The workout's name and date above the sets of the exercise in it. */
@Composable
private fun PerformanceCard(performance: ExercisePerformance) {
    val dateFormatter = rememberDateFormatter()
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

@Composable
private fun rememberDateFormatter(): DateTimeFormatter = remember {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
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
