package com.jonatanbengtsson.liftnotes.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.liftnotes.data.WorkoutSet
import com.jonatanbengtsson.liftnotes.ui.SecondaryText
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme

/**
 * The [title] and [subtitle] above a table of the [sets], where those at [recordIndexes] are marked as having
 * beaten a record. Tapping the title opens what it names, which [openLabel] tells screen readers.
 */
@Composable
internal fun SetsCard(
    title: String,
    sets: List<WorkoutSet>,
    recordIndexes: Set<Int>,
    openLabel: String,
    onOpen: () -> Unit,
    subtitle: String? = null
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = openLabel, onClick = onOpen)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) SecondaryText(subtitle)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SetTable(
            sets = sets,
            recordIndexes = recordIndexes,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SetsCardPreview() {
    LiftnotesTheme {
        SetsCard(
            title = "Push Day",
            subtitle = "Oct 7, 2026",
            sets = listOf(WorkoutSet(reps = 8, weightGrams = 62_500), WorkoutSet(reps = 6, weightGrams = 65_000)),
            recordIndexes = setOf(1),
            openLabel = "Show workout",
            onOpen = {}
        )
    }
}
