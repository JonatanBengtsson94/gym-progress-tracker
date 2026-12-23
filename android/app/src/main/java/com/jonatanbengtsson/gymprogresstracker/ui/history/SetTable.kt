package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.workout.SET_NUMBER_WIDTH
import com.jonatanbengtsson.gymprogresstracker.ui.workout.SetColumnHeader

/** The number, weight and reps of each set, below column headers. Those at [recordIndexes] are marked as having beaten a record. */
@Composable
internal fun SetTable(sets: List<WorkoutSet>, modifier: Modifier = Modifier, recordIndexes: Set<Int> = emptySet()) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SetColumnHeader(stringResource(R.string.workout_set_number), Modifier.width(SET_NUMBER_WIDTH))
            SetColumnHeader(stringResource(R.string.workout_set_weight), Modifier.weight(1f))
            SetColumnHeader(stringResource(R.string.workout_set_reps), Modifier.weight(1f))
            if (recordIndexes.isNotEmpty()) Spacer(Modifier.width(RECORD_ICON_SIZE))
        }
        sets.forEachIndexed { index, set ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SetValue("${index + 1}", Modifier.width(SET_NUMBER_WIDTH))
                SetValue(set.weightKg, Modifier.weight(1f))
                SetValue("${set.reps}", Modifier.weight(1f))
                if (index in recordIndexes) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trophy),
                        contentDescription = stringResource(R.string.workout_set_record, index + 1),
                        modifier = Modifier.size(RECORD_ICON_SIZE)
                    )
                } else if (recordIndexes.isNotEmpty()) {
                    Spacer(Modifier.width(RECORD_ICON_SIZE))
                }
            }
        }
    }
}

private val RECORD_ICON_SIZE = 20.dp

@Composable
internal fun SetValue(text: String, modifier: Modifier) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = modifier)
}
