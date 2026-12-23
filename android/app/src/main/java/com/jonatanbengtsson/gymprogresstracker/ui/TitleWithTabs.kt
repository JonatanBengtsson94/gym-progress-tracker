package com.jonatanbengtsson.gymprogresstracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/** A screen's [title] above a tab for each of the string resources in [tabTitles]. */
@Composable
internal fun TitleWithTabs(
    title: String,
    tabTitles: List<Int>,
    selectedIndex: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
        )
        PrimaryTabRow(selectedTabIndex = selectedIndex) {
            tabTitles.forEachIndexed { index, tabTitle ->
                Tab(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    text = { Text(stringResource(tabTitle)) }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun TitleWithTabsPreview() {
    GymProgressTrackerTheme {
        TitleWithTabs(
            title = "Bench Press",
            tabTitles = listOf(R.string.exercise_history_tab_history, R.string.exercise_history_tab_records),
            selectedIndex = 0,
            onSelect = {}
        )
    }
}
