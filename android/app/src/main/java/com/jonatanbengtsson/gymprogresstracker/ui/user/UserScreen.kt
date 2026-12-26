package com.jonatanbengtsson.gymprogresstracker.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.ui.SecondaryText
import com.jonatanbengtsson.gymprogresstracker.ui.history.WorkoutRow
import com.jonatanbengtsson.gymprogresstracker.ui.measurements.MeasurementRow
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.LocalDate
import kotlin.uuid.Uuid

@Composable
fun UserScreen(
    onLogIn: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    onMeasurementClick: (measurementId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserViewModel = viewModel(factory = UserViewModel.Factory)
) {
    UserContent(
        uiState = viewModel.uiState,
        today = rememberToday(),
        onLogIn = onLogIn,
        onWorkoutClick = onWorkoutClick,
        onMeasurementClick = onMeasurementClick,
        modifier = modifier
    )
}

@Composable
fun UserContent(
    uiState: UserUiState,
    today: LocalDate,
    onLogIn: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    onMeasurementClick: (measurementId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (uiState.username == null) {
                Text(text = stringResource(R.string.user_not_logged_in), style = MaterialTheme.typography.headlineMedium)
            } else {
                Text(
                    text = stringResource(if (uiState.isLoggedIn) R.string.user_logged_in_as else R.string.user_logged_out),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(text = uiState.username, style = MaterialTheme.typography.headlineMedium)
            }
            SyncStatus(uiState)
        }
        if (!uiState.isLoggedIn) {
            Button(onClick = onLogIn, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.user_log_in_to_sync))
            }
        }
        HorizontalDivider()
        Days(uiState.workoutsByDay, uiState.measurementsByDay, today, onWorkoutClick, onMeasurementClick)
    }
}

/** The calendar above the workouts and measurements of the day selected in it. */
@Composable
private fun Days(
    workoutsByDay: Map<LocalDate, List<CompletedWorkout>>,
    measurementsByDay: Map<LocalDate, List<Measurement>>,
    today: LocalDate,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    onMeasurementClick: (measurementId: Uuid) -> Unit
) {
    var selectedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }

    WorkoutCalendar(
        workoutDays = workoutsByDay.keys,
        today = today,
        selectedDay = selectedDay,
        onSelectDay = { selectedDay = it },
        measurementDays = measurementsByDay.keys
    )
    val shownWorkouts = workoutsByDay[selectedDay].orEmpty()
    selectedDay?.let { day ->
        if (shownWorkouts.isEmpty()) {
            HorizontalDivider()
            EmptyDayText(day, today)
        }
    }
    shownWorkouts.forEach { workout ->
        key(workout.id) {
            HorizontalDivider()
            WorkoutRow(workout, onClick = { onWorkoutClick(workout.id) })
        }
    }
    measurementsByDay[selectedDay].orEmpty().forEach { measurement ->
        key(measurement.id) {
            HorizontalDivider()
            MeasurementRow(measurement, onClick = { onMeasurementClick(measurement.id) })
        }
    }
}

/** How syncing is going, or how many changes are waiting for it. */
@Composable
private fun SyncStatus(uiState: UserUiState) {
    when {
        uiState.isSyncing -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            SecondaryText(stringResource(R.string.user_syncing))
        }
        uiState.isLoggedIn && uiState.syncErrorMessage != null -> Text(
            text = stringResource(uiState.syncErrorMessage),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
        uiState.pendingChanges > 0 ->
            SecondaryText(pluralStringResource(R.plurals.user_pending, uiState.pendingChanges, uiState.pendingChanges))
        uiState.isLoggedIn -> SecondaryText(stringResource(R.string.user_all_synced))
    }
}

@Preview(showBackground = true)
@Composable
fun UserContentPreview() {
    GymProgressTrackerTheme {
        UserContent(
            uiState = UserUiState(
                username = "alice",
                isLoggedIn = true,
                pendingChanges = 2,
                workoutsByDay = mapOf(LocalDate.of(2026, 10, 5) to emptyList(), LocalDate.of(2026, 10, 9) to emptyList())
            ),
            today = LocalDate.of(2026, 10, 16),
            onLogIn = {},
            onWorkoutClick = {},
            onMeasurementClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun UserContentNotLoggedInPreview() {
    GymProgressTrackerTheme {
        UserContent(uiState = UserUiState(pendingChanges = 1), today = LocalDate.of(2026, 10, 16), onLogIn = {}, onWorkoutClick = {}, onMeasurementClick = {})
    }
}

@Preview(showBackground = true)
@Composable
fun UserContentLoggedOutPreview() {
    GymProgressTrackerTheme {
        UserContent(uiState = UserUiState(username = "alice", pendingChanges = 1), today = LocalDate.of(2026, 10, 16), onLogIn = {}, onWorkoutClick = {}, onMeasurementClick = {})
    }
}
