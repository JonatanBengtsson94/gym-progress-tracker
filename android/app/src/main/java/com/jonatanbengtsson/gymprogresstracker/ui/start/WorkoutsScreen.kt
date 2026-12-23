package com.jonatanbengtsson.gymprogresstracker.ui.start

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutTemplate
import com.jonatanbengtsson.gymprogresstracker.ui.TitleWithTabs
import com.jonatanbengtsson.gymprogresstracker.ui.history.HistoryScreen
import kotlin.uuid.Uuid

private enum class WorkoutsTab(@StringRes val title: Int) {
    Start(R.string.workouts_tab_start),
    History(R.string.workouts_tab_history)
}

/** A tab to start or continue a workout, and one with the completed workouts. */
@Composable
fun WorkoutsScreen(
    onStartNewWorkout: () -> Unit,
    onContinueWorkout: () -> Unit,
    onStartFromTemplate: (WorkoutTemplate) -> Unit,
    onWorkoutClick: (workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(WorkoutsTab.Start) }

    Column(modifier = modifier.fillMaxSize()) {
        TitleWithTabs(
            title = stringResource(R.string.workouts_title),
            tabTitles = WorkoutsTab.entries.map { it.title },
            selectedIndex = selectedTab.ordinal,
            onSelect = { selectedTab = WorkoutsTab.entries[it] },
            modifier = Modifier.padding(top = 24.dp)
        )
        when (selectedTab) {
            WorkoutsTab.Start -> StartWorkoutScreen(
                onStartNewWorkout = onStartNewWorkout,
                onContinueWorkout = onContinueWorkout,
                onStartFromTemplate = onStartFromTemplate,
                modifier = Modifier.weight(1f)
            )
            WorkoutsTab.History -> HistoryScreen(onWorkoutClick = onWorkoutClick, modifier = Modifier.weight(1f))
        }
    }
}
