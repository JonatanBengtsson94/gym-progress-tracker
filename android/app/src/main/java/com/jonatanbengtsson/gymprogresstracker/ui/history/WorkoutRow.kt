package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.ui.workout.ExerciseSummary
import com.jonatanbengtsson.gymprogresstracker.ui.workout.formatElapsed
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The workout's name above the date it was completed, how long it took and a summary of its exercises. */
@Composable
internal fun WorkoutRow(workout: CompletedWorkout, onClick: () -> Unit) {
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
