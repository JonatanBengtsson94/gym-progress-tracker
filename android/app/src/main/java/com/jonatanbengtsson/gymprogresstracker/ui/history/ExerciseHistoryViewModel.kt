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
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.uuid.Uuid

/** The sets of one exercise in a completed workout. */
data class ExercisePerformance(
    val workoutId: Uuid,
    val workoutName: String,
    val completedAt: Instant,
    val sets: List<WorkoutSet>
)

data class ExerciseHistoryUiState(
    /** Empty until the workouts have been read from disk. */
    val exerciseName: String = "",
    /** One for each completed workout with the exercise, newest first, or null until they have been read from disk. */
    val performances: List<ExercisePerformance>? = null
)

/** Shows every completed set of the exercise [exerciseId]. */
class ExerciseHistoryViewModel(
    exerciseId: Uuid,
    workoutsRepository: WorkoutsRepository,
    exercisesRepository: ExercisesRepository
) : ViewModel() {

    var uiState by mutableStateOf(ExerciseHistoryUiState())
        private set

    init {
        viewModelScope.launch {
            combine(workoutsRepository.completedWorkouts, exercisesRepository.exercises, ::Pair).collect { (workouts, exercises) ->
                val matches = workouts.flatMap { workout ->
                    workout.exercises.filter { it.exerciseId == exerciseId }.map { workout to it }
                }
                uiState = ExerciseHistoryUiState(
                    exerciseName = matches.firstOrNull()?.second?.name
                        ?: exercises.find { it.id == exerciseId }?.name
                        ?: uiState.exerciseName,
                    performances = matches.map { (workout, exercise) ->
                        ExercisePerformance(workout.id, workout.name, workout.completedAt, exercise.sets)
                    }
                )
            }
        }
    }

    companion object {
        fun factory(exerciseId: Uuid): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExerciseHistoryViewModel(exerciseId, appContainer.workoutsRepository, appContainer.exercisesRepository) }
        }
    }
}
