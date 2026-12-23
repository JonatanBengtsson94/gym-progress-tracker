package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import java.time.Instant
import kotlin.uuid.Uuid

private enum class MeasurementsTab(@StringRes val title: Int) {
    Log(R.string.measurements_tab_log),
    History(R.string.measurements_tab_history)
}

/** [newMeasurementViewModel] holds the measurement being logged. */
@Composable
fun MeasurementsScreen(
    onMeasurementClick: (measurementId: Uuid) -> Unit,
    newMeasurementViewModel: EditMeasurementViewModel,
    modifier: Modifier = Modifier,
    viewModel: MeasurementsViewModel = viewModel(factory = MeasurementsViewModel.Factory)
) {
    MeasurementsContent(
        uiState = viewModel.uiState,
        newMeasurement = newMeasurementViewModel.uiState,
        onInputChange = newMeasurementViewModel::updateInput,
        onSave = newMeasurementViewModel::save,
        onStartNew = newMeasurementViewModel::startNew,
        onMeasurementClick = onMeasurementClick,
        modifier = modifier
    )
}

/** A form to log a measurement and, in a tab of its own, the ones logged so far, which is shown once one is saved. */
@Composable
fun MeasurementsContent(
    uiState: MeasurementsUiState,
    newMeasurement: EditMeasurementUiState,
    onInputChange: (MeasurementType, String) -> Unit,
    onSave: () -> Unit,
    onStartNew: () -> Unit,
    onMeasurementClick: (measurementId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(MeasurementsTab.Log) }

    LaunchedEffect(newMeasurement.isDone) {
        if (newMeasurement.isDone) {
            selectedTab = MeasurementsTab.History
            onStartNew()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.measurements_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 12.dp)
        )
        PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
            MeasurementsTab.entries.forEach { tab ->
                Tab(
                    selected = tab == selectedTab,
                    onClick = { selectedTab = tab },
                    text = { Text(stringResource(tab.title)) }
                )
            }
        }
        when (selectedTab) {
            MeasurementsTab.Log -> MeasurementForm(
                uiState = newMeasurement,
                saveText = stringResource(R.string.measurements_save),
                onInputChange = onInputChange,
                onSave = onSave,
                modifier = Modifier.weight(1f)
            )
            MeasurementsTab.History -> MeasurementList(uiState.measurements, onMeasurementClick, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MeasurementList(
    measurements: List<Measurement>?,
    onMeasurementClick: (measurementId: Uuid) -> Unit,
    modifier: Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (measurements?.isEmpty() == true) {
            item {
                Text(
                    text = stringResource(R.string.measurements_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // Keys must be saveable in instance state, which a Uuid isn't.
        itemsIndexed(measurements.orEmpty(), key = { _, measurement -> measurement.id.toString() }) { index, measurement ->
            Column {
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                MeasurementRow(measurement, onClick = { onMeasurementClick(measurement.id) })
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MeasurementsContentPreview() {
    GymProgressTrackerTheme {
        MeasurementsContent(
            uiState = MeasurementsUiState(emptyList()),
            newMeasurement = EditMeasurementUiState(inputs = mapOf(MeasurementType.Weight to "82.5")),
            onInputChange = { _, _ -> },
            onSave = {},
            onStartNew = {},
            onMeasurementClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MeasurementListPreview() {
    GymProgressTrackerTheme {
        MeasurementList(
            measurements = listOf(
                Measurement(
                    id = Uuid.fromLongs(0, 2),
                    measuredAt = Instant.parse("2026-10-09T06:30:00Z"),
                    values = MeasurementType.entries.associateWith { if (it == MeasurementType.Weight) 82500 else 385 }
                ),
                Measurement(
                    id = Uuid.fromLongs(0, 1),
                    measuredAt = Instant.parse("2026-10-02T06:30:00Z"),
                    values = mapOf(MeasurementType.Weight to 83100)
                )
            ),
            onMeasurementClick = {},
            modifier = Modifier
        )
    }
}
