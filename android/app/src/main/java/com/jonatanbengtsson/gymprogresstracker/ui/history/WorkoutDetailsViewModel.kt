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
import com.jonatanbengtsson.gymprogresstracker.data.recordIndexes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

data class WorkoutDetailsUiState(
    /** Null until it has been read from disk. Stays as last read if the workout is removed from the device. */
    val workout: CompletedWorkout? = null,
    /** The indexes of the sets that beat a record from before the workout, by exercise id. Has only exercises with such sets. */
    val recordIndexes: Map<Uuid, Set<Int>> = emptyMap(),
    /** True if there was no such workout to begin with, as when a friend has deleted it. */
    val isMissing: Boolean = false,
    val isDeleted: Boolean = false
)

/** Shows the workout [workoutId] of [completedWorkouts], which are newest first, and deletes it if it's the user's own. */
class WorkoutDetailsViewModel(
    private val workoutId: Uuid,
    completedWorkouts: Flow<List<CompletedWorkout>>,
    private val workoutsRepository: WorkoutsRepository
) : ViewModel() {

    var uiState by mutableStateOf(WorkoutDetailsUiState())
        private set

    init {
        viewModelScope.launch {
            completedWorkouts.collect { workouts ->
                val index = workouts.indexOfFirst { it.id == workoutId }
                if (index == -1) {
                    uiState = uiState.copy(isMissing = uiState.workout == null)
                    return@collect
                }
                val workout = workouts[index]
                uiState = uiState.copy(
                    workout = workout,
                    recordIndexes = recordIndexes(workout, workouts.drop(index + 1)),
                    isMissing = false
                )
            }
        }
    }

    private fun recordIndexes(workout: CompletedWorkout, earlierWorkouts: List<CompletedWorkout>): Map<Uuid, Set<Int>> =
        workout.exercises
            .associate { it.exerciseId to it.sets.recordIndexes(it.exerciseId, earlierWorkouts) }
            .filterValues { it.isNotEmpty() }

    fun delete() {
        viewModelScope.launch {
            workoutsRepository.delete(workoutId)
            uiState = uiState.copy(isDeleted = true)
        }
    }

    companion object {
        /** For a workout of the friend [friendId], or the user's own if it's null. */
        fun factory(workoutId: Uuid, friendId: Int?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorkoutDetailsViewModel(workoutId, appContainer.completedWorkouts(friendId), appContainer.workoutsRepository)
            }
        }
    }
}
