package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.ui.history.WorkoutRow
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import com.jonatanbengtsson.gymprogresstracker.ui.user.EmptyDayText
import com.jonatanbengtsson.gymprogresstracker.ui.user.WorkoutCalendar
import com.jonatanbengtsson.gymprogresstracker.ui.user.rememberToday
import java.time.Instant
import java.time.LocalDate
import kotlin.uuid.Uuid

/** The workouts of [friend]. [onBack] is also called once the user has removed them as a friend. */
@Composable
fun FriendProfileScreen(
    friend: Friend,
    onBack: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FriendProfileViewModel = viewModel(factory = FriendProfileViewModel.factory(friend.userId))
) {
    LaunchedEffect(viewModel.uiState.isRemoved) {
        if (viewModel.uiState.isRemoved) onBack()
    }

    FriendProfileContent(
        friend = friend,
        uiState = viewModel.uiState,
        today = rememberToday(),
        onBack = onBack,
        onRetry = viewModel::load,
        onRemove = viewModel::removeFriend,
        onWorkoutClick = onWorkoutClick,
        modifier = modifier
    )
}

@Composable
fun FriendProfileContent(
    friend: Friend,
    uiState: FriendProfileUiState,
    today: LocalDate,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.friend_back)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = { confirmRemove = true },
                enabled = !uiState.isRemoving,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.friend_remove))
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(text = friend.fullName, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = friend.username,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (uiState.workouts == null || uiState.errorMessage != null) {
                item { FriendWorkoutsStatus(uiState.errorMessage, onRetry) }
            }
            if (uiState.workouts != null) {
                item {
                    WorkoutCalendar(
                        workoutDays = uiState.workoutsByDay.keys,
                        today = today,
                        selectedDay = selectedDay,
                        onSelectDay = { selectedDay = it }
                    )
                }
                val day = selectedDay
                val shownWorkouts = if (day == null) uiState.workouts else uiState.workoutsByDay[day].orEmpty()
                if (day != null && shownWorkouts.isEmpty()) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                        EmptyDayText(day, today)
                    }
                } else if (shownWorkouts.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.friend_no_workouts),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Keys must be saveable in instance state, which a Uuid isn't.
                items(shownWorkouts, key = { it.id.toString() }) { workout ->
                    Column {
                        HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                        WorkoutRow(workout, onClick = { onWorkoutClick(workout.id) })
                    }
                }
            }
        }
    }

    if (confirmRemove) {
        RemoveFriendDialog(
            name = friend.fullName,
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
            onDismiss = { confirmRemove = false }
        )
    }
}

@Composable
private fun RemoveFriendDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.friend_remove_title, name)) },
        text = { Text(stringResource(R.string.friend_remove_text)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.friend_remove_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.friend_remove_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun FriendProfileContentPreview() {
    GymProgressTrackerTheme {
        FriendProfileContent(
            friend = Friend(2, "bob", "Bob", "Brown"),
            uiState = FriendProfileUiState(
                workouts = listOf(
                    CompletedWorkout(
                        id = Uuid.fromLongs(0, 1),
                        templateId = Uuid.fromLongs(0, 10),
                        name = "Push Day",
                        startedAt = Instant.parse("2026-10-05T17:00:00Z"),
                        completedAt = Instant.parse("2026-10-05T18:05:00Z"),
                        exercises = emptyList()
                    )
                )
            ),
            today = LocalDate.of(2026, 10, 16),
            onBack = {},
            onRetry = {},
            onRemove = {},
            onWorkoutClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun RemoveFriendDialogPreview() {
    GymProgressTrackerTheme {
        RemoveFriendDialog(name = "Bob Brown", onConfirm = {}, onDismiss = {})
    }
}
