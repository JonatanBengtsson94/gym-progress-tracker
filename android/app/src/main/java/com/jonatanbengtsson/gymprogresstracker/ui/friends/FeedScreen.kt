package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FeedEntry
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.SecondaryText
import com.jonatanbengtsson.gymprogresstracker.ui.history.WorkoutRow
import com.jonatanbengtsson.gymprogresstracker.ui.measurements.MeasurementRow
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import java.time.Instant
import kotlin.uuid.Uuid

/** The workouts and measurements of the user's friends. */
@Composable
fun FeedScreen(
    onWorkoutClick: (friendId: Int, workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FeedViewModel = viewModel(factory = FeedViewModel.Factory)
) {
    FeedContent(
        uiState = viewModel.uiState,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onWorkoutClick = { friendId, workoutId ->
            viewModel.prepareToOpenWorkout(friendId)
            onWorkoutClick(friendId, workoutId)
        },
        modifier = modifier
    )
}

/** [onLoadMore] is called when the end of the entries is scrolled to and there are more. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedContent(
    uiState: FeedUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onWorkoutClick: (friendId: Int, workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!uiState.isLoggedIn) {
        SecondaryText(stringResource(R.string.feed_not_logged_in), modifier.padding(24.dp))
        return
    }
    val listState = rememberLazyListState()
    val isRefreshing by rememberUpdatedState(uiState.isRefreshing)
    LaunchedEffect(listState) {
        // The list stays at the entry it was at when something is added above it, which would hide what's new.
        snapshotFlow { isRefreshing }.drop(1).filter { !it }.collect { listState.scrollToItem(0) }
    }

    PullToRefreshBox(isRefreshing = uiState.isRefreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.errorMessage != null) {
                item { FetchStatus(uiState.errorMessage, onRetry = onRefresh) }
            }
            if (uiState.entries?.isEmpty() == true) {
                item { SecondaryText(stringResource(R.string.feed_empty)) }
            }
            itemsIndexed(uiState.entries.orEmpty(), key = { _, entry -> entry.key }) { index, entry ->
                Column {
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                    FeedEntryRow(entry, onWorkoutClick)
                }
            }
            if (uiState.moreUntil != null && !uiState.isRefreshing) {
                item {
                    LaunchedEffect(uiState.moreUntil) { onLoadMore() }
                    FetchStatus(uiState.moreErrorMessage, onRetry = onLoadMore)
                }
            }
        }
    }
}

/** The friend's name above what they logged. Only a workout can be opened. */
@Composable
private fun FeedEntryRow(entry: FeedEntry, onWorkoutClick: (friendId: Int, workoutId: Uuid) -> Unit) {
    Column {
        Text(
            text = entry.friend.fullName,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        when (entry) {
            is FeedEntry.Workout -> WorkoutRow(entry.workout, onClick = { onWorkoutClick(entry.friend.userId, entry.workout.id) })
            is FeedEntry.Measured -> MeasurementRow(entry.measurement, onClick = null)
        }
    }
}

@Preview(showBackground = true)
@Composable
fun FeedContentPreview() {
    val bob = Friend(2, "bob", "Bob", "Brown")
    GymProgressTrackerTheme {
        FeedContent(
            uiState = FeedUiState(
                isLoggedIn = true,
                entries = listOf(
                    FeedEntry.Workout(
                        bob,
                        CompletedWorkout(
                            id = Uuid.fromLongs(0, 1),
                            templateId = Uuid.fromLongs(0, 10),
                            name = "Push Day",
                            startedAt = Instant.parse("2026-10-05T17:00:00Z"),
                            completedAt = Instant.parse("2026-10-05T18:05:00Z"),
                            exercises = listOf(WorkoutExercise(Uuid.fromLongs(0, 20), "Bench Press", listOf(WorkoutSet(8, 60_000))))
                        )
                    ),
                    FeedEntry.Measured(
                        Friend(3, "carol", "Carol", "Clark"),
                        Measurement(
                            id = Uuid.fromLongs(0, 2),
                            measuredAt = Instant.parse("2026-10-05T06:30:00Z"),
                            values = mapOf(MeasurementType.Weight to 62_500, MeasurementType.LeftArm to 305)
                        )
                    )
                )
            ),
            onRefresh = {},
            onLoadMore = {},
            onWorkoutClick = { _, _ -> }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FeedContentEmptyPreview() {
    GymProgressTrackerTheme {
        FeedContent(
            uiState = FeedUiState(isLoggedIn = true, entries = emptyList()),
            onRefresh = {},
            onLoadMore = {},
            onWorkoutClick = { _, _ -> }
        )
    }
}
