package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

data class WorkoutDetailsUiState(
    /** Null until it has been read from disk. Stays as last read if the workout is removed from the device. */
    val workout: CompletedWorkout? = null
)

/** Shows the completed workout [workoutId]. */
class WorkoutDetailsViewModel(workoutId: Uuid, workoutsRepository: WorkoutsRepository) : ViewModel() {

    var uiState by mutableStateOf(WorkoutDetailsUiState())
        private set

    init {
        viewModelScope.launch {
            workoutsRepository.completedWorkouts
                .mapNotNull { workouts -> workouts.find { it.id == workoutId } }
                .collect { workout -> uiState = uiState.copy(workout = workout) }
        }
    }

    companion object {
        fun factory(workoutId: Uuid): ViewModelProvider.Factory = viewModelFactory {
            initializer { WorkoutDetailsViewModel(workoutId, appContainer.workoutsRepository) }
        }
    }
}
