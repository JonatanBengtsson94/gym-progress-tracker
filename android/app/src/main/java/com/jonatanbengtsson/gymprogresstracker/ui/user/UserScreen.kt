package com.jonatanbengtsson.gymprogresstracker.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.ui.friends.FriendsSection
import com.jonatanbengtsson.gymprogresstracker.ui.friends.FriendsViewModel
import com.jonatanbengtsson.gymprogresstracker.ui.history.WorkoutRow
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.LocalDate
import kotlin.uuid.Uuid

@Composable
fun UserScreen(
    onLogIn: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserViewModel = viewModel(factory = UserViewModel.Factory),
    friendsViewModel: FriendsViewModel = viewModel(factory = FriendsViewModel.Factory)
) {
    LaunchedEffect(viewModel.uiState.logInRequested) {
        if (viewModel.uiState.logInRequested) {
            viewModel.onLogInShown()
            onLogIn()
        }
    }

    // Read again on resume, as the date may have changed while the app was in the background.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }

    UserContent(
        uiState = viewModel.uiState,
        today = today,
        onSync = viewModel::sync,
        onWorkoutClick = onWorkoutClick,
        modifier = modifier,
        friendsSection = { FriendsSection(viewModel = friendsViewModel) }
    )
}

@Composable
fun UserContent(
    uiState: UserUiState,
    today: LocalDate,
    onSync: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    friendsSection: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.username == null) {
            Text(text = stringResource(R.string.user_not_logged_in), style = MaterialTheme.typography.headlineMedium)
        } else {
            Column {
                Text(
                    text = stringResource(if (uiState.isLoggedIn) R.string.user_logged_in_as else R.string.user_logged_out),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(text = uiState.username, style = MaterialTheme.typography.headlineMedium)
            }
        }
        HorizontalDivider()
        SyncSection(uiState = uiState, onSync = onSync)
        HorizontalDivider()
        friendsSection()
        HorizontalDivider()
        WorkoutsByDay(workoutsByDay = uiState.workoutsByDay, today = today, onWorkoutClick = onWorkoutClick)
    }
}

/** The calendar above the workouts of the day selected in it. */
@Composable
private fun WorkoutsByDay(
    workoutsByDay: Map<LocalDate, List<CompletedWorkout>>,
    today: LocalDate,
    onWorkoutClick: (workoutId: Uuid) -> Unit
) {
    var selectedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }

    WorkoutCalendar(
        workoutDays = workoutsByDay.keys,
        today = today,
        selectedDay = selectedDay,
        onSelectDay = { selectedDay = it }
    )
    workoutsByDay[selectedDay].orEmpty().forEach { workout ->
        key(workout.id) {
            HorizontalDivider()
            WorkoutRow(workout, onClick = { onWorkoutClick(workout.id) })
        }
    }
}

@Composable
private fun SyncSection(uiState: UserUiState, onSync: () -> Unit) {
    val pendingWorkouts = uiState.pendingWorkouts
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pendingWorkouts > 0) {
            StatusText(pluralStringResource(R.plurals.user_pending, pendingWorkouts, pendingWorkouts))
        } else if (uiState.username != null) {
            StatusText(stringResource(R.string.user_all_synced))
        }
        Button(
            onClick = onSync,
            enabled = !uiState.isSyncing,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (uiState.isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(if (uiState.isLoggedIn) R.string.user_sync else R.string.user_log_in_to_sync))
            }
        }
        if (uiState.syncErrorMessage != null) {
            Text(
                text = stringResource(uiState.syncErrorMessage),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun StatusText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview(showBackground = true)
@Composable
fun UserContentPreview() {
    GymProgressTrackerTheme {
        UserContent(
            uiState = UserUiState(
                username = "alice",
                isLoggedIn = true,
                pendingWorkouts = 2,
                workoutsByDay = mapOf(LocalDate.of(2026, 10, 5) to emptyList(), LocalDate.of(2026, 10, 9) to emptyList())
            ),
            today = LocalDate.of(2026, 10, 16),
            onSync = {},
            onWorkoutClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun UserContentNotLoggedInPreview() {
    GymProgressTrackerTheme {
        UserContent(uiState = UserUiState(pendingWorkouts = 1), today = LocalDate.of(2026, 10, 16), onSync = {}, onWorkoutClick = {})
    }
}

@Preview(showBackground = true)
@Composable
fun UserContentLoggedOutPreview() {
    GymProgressTrackerTheme {
        UserContent(uiState = UserUiState(username = "alice", pendingWorkouts = 1), today = LocalDate.of(2026, 10, 16), onSync = {}, onWorkoutClick = {})
    }
}
