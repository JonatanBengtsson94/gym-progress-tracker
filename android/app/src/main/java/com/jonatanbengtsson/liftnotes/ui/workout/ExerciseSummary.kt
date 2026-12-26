package com.jonatanbengtsson.liftnotes.ui.workout

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.WorkoutExercise
import com.jonatanbengtsson.liftnotes.ui.ExpandableSummary

/** The number of exercises, which expands to list their names when tapped. Shows nothing if there are none. */
@Composable
fun ExerciseSummary(exercises: List<WorkoutExercise>, modifier: Modifier = Modifier) {
    if (exercises.isEmpty()) return
    ExpandableSummary(
        text = pluralStringResource(R.plurals.workout_exercise_count, exercises.size, exercises.size),
        modifier = modifier
    ) {
        exercises.forEach { exercise ->
            Text(text = exercise.name, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
