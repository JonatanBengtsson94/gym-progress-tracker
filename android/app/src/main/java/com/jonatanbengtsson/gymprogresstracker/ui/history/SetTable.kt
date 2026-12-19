package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.workout.SET_NUMBER_WIDTH
import com.jonatanbengtsson.gymprogresstracker.ui.workout.SetColumnHeader

/** The number, weight and reps of each set, below column headers. */
@Composable
internal fun SetTable(sets: List<WorkoutSet>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SetColumnHeader(stringResource(R.string.workout_set_number), Modifier.width(SET_NUMBER_WIDTH))
            SetColumnHeader(stringResource(R.string.workout_set_weight), Modifier.weight(1f))
            SetColumnHeader(stringResource(R.string.workout_set_reps), Modifier.weight(1f))
        }
        sets.forEachIndexed { index, set ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SetValue("${index + 1}", Modifier.width(SET_NUMBER_WIDTH))
                SetValue(set.weightKg, Modifier.weight(1f))
                SetValue("${set.reps}", Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun SetValue(text: String, modifier: Modifier) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = modifier)
}
