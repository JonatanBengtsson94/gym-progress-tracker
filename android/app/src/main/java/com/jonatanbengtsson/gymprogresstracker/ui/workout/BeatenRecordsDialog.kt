package com.jonatanbengtsson.gymprogresstracker.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.AchievedSet
import com.jonatanbengtsson.gymprogresstracker.data.BeatenRecord
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Congratulates the user on the [records] they beat, each with the old record and when it was set. */
@Composable
fun BeatenRecordsDialog(records: List<BeatenRecord>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_trophy), contentDescription = null, modifier = Modifier.size(48.dp)) },
        title = { Text(stringResource(R.string.beaten_records_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(pluralStringResource(R.plurals.beaten_records_text, records.size, records.size), textAlign = TextAlign.Center)
                records.forEach { BeatenRecordSummary(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.beaten_records_close)) }
        }
    )
}

@Composable
private fun BeatenRecordSummary(record: BeatenRecord) {
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()) }
    val (previousSet, achievedAt) = record.previous
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = record.exerciseName, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text = stringResource(R.string.beaten_records_set, record.set.weightKg, record.set.reps),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(
                R.string.beaten_records_previous,
                stringResource(R.string.beaten_records_set, previousSet.weightKg, previousSet.reps),
                dateFormatter.format(achievedAt)
            ),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true)
@Composable
fun BeatenRecordsDialogPreview() {
    GymProgressTrackerTheme {
        BeatenRecordsDialog(
            records = listOf(
                BeatenRecord(
                    exerciseName = "Squat (Barbell)",
                    set = WorkoutSet(reps = 3, weightGrams = 110_000),
                    previous = AchievedSet(WorkoutSet(reps = 3, weightGrams = 105_000), Instant.parse("2026-10-04T18:00:00Z"))
                ),
                BeatenRecord(
                    exerciseName = "Bench Press (Barbell)",
                    set = WorkoutSet(reps = 6, weightGrams = 62_500),
                    previous = AchievedSet(WorkoutSet(reps = 8, weightGrams = 60_000), Instant.parse("2026-09-30T18:00:00Z"))
                )
            ),
            onDismiss = {}
        )
    }
}
