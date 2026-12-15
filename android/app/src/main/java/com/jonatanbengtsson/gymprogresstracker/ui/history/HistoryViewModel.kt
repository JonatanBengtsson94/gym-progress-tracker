package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import kotlinx.coroutines.launch

data class HistoryUiState(
    /** The completed workouts, newest first, or null until they have been read from disk. */
    val workouts: List<CompletedWorkout>? = null
)

class HistoryViewModel(workoutsRepository: WorkoutsRepository) : ViewModel() {

    var uiState by mutableStateOf(HistoryUiState())
        private set

    init {
        viewModelScope.launch {
            workoutsRepository.completedWorkouts.collect { workouts -> uiState = uiState.copy(workouts = workouts) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { HistoryViewModel(appContainer.workoutsRepository) }
        }
    }
}
