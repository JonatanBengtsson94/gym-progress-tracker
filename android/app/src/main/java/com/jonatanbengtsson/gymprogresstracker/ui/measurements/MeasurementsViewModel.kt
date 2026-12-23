package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

data class MeasurementsUiState(
    /** Newest first, or null until they have been read from disk. */
    val measurements: List<Measurement>? = null
)

/** Shows the user's measurements. */
class MeasurementsViewModel(measurements: Flow<List<Measurement>>) : ViewModel() {

    var uiState by mutableStateOf(MeasurementsUiState())
        private set

    init {
        viewModelScope.launch {
            measurements.collect { uiState = MeasurementsUiState(it) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { MeasurementsViewModel(appContainer.measurementsRepository.measurements) }
        }
    }
}
