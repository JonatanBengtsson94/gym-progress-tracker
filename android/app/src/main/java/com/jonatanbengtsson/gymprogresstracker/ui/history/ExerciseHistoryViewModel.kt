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
import com.jonatanbengtsson.gymprogresstracker.data.AchievedSet
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.recordFor
import com.jonatanbengtsson.gymprogresstracker.data.recordIndexes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.uuid.Uuid

/** The sets of one exercise in a completed workout. Those at [recordIndexes] beat a record from before the workout. */
data class ExercisePerformance(
    val workoutId: Uuid,
    val workoutName: String,
    val completedAt: Instant,
    val sets: List<WorkoutSet>,
    val recordIndexes: Set<Int> = emptySet()
)

/** The heaviest [set] with at least [reps] reps, and when the workout it was first done in was completed. */
data class RepRecord(val reps: Int, val set: WorkoutSet, val achievedAt: Instant)

data class ExerciseHistoryUiState(
    /** Empty until the workouts have been read from disk. */
    val exerciseName: String = "",
    /** One for each completed workout with the exercise, newest first, or null until they have been read from disk. */
    val performances: List<ExercisePerformance>? = null
) {
    /** The heaviest weight lifted for each number of reps, from 1 up to the most reps done in a set. */
    val records: List<RepRecord> = repRecords(performances.orEmpty())
}

/** A set counts towards every number of reps up to its own, so 120 kg for 3 reps is also 120 kg for 1 and 2. */
private fun repRecords(performances: List<ExercisePerformance>): List<RepRecord> {
    val sets = performances.flatMap { performance -> performance.sets.map { AchievedSet(it, performance.completedAt) } }
    val maxReps = sets.maxOfOrNull { it.set.reps } ?: return emptyList()
    return (1..maxReps).mapNotNull { reps ->
        sets.recordFor(reps)?.let { (set, achievedAt) -> RepRecord(reps, set, achievedAt) }
    }
}

/** Shows every set of the exercise [exerciseId] in [completedWorkouts], which are newest first. */
class ExerciseHistoryViewModel(
    exerciseId: Uuid,
    completedWorkouts: Flow<List<CompletedWorkout>>,
    exercisesRepository: ExercisesRepository
) : ViewModel() {

    var uiState by mutableStateOf(ExerciseHistoryUiState())
        private set

    init {
        viewModelScope.launch {
            combine(completedWorkouts, exercisesRepository.exercises, ::Pair).collect { (workouts, exercises) ->
                val matches = workouts.flatMap { workout ->
                    workout.exercises.filter { it.exerciseId == exerciseId }.map { workout to it }
                }
                val workoutsWithExercise = matches.map { (workout, _) -> workout }
                uiState = ExerciseHistoryUiState(
                    exerciseName = matches.firstOrNull()?.second?.name
                        ?: exercises.find { it.id == exerciseId }?.name
                        ?: uiState.exerciseName,
                    performances = matches.mapIndexed { index, (workout, exercise) ->
                        ExercisePerformance(
                            workoutId = workout.id,
                            workoutName = workout.name,
                            completedAt = workout.completedAt,
                            sets = exercise.sets,
                            recordIndexes = exercise.sets.recordIndexes(exerciseId, workoutsWithExercise.drop(index + 1))
                        )
                    }
                )
            }
        }
    }

    companion object {
        /** For the workouts of the friend [friendId], or the user's own if it's null. */
        fun factory(exerciseId: Uuid, friendId: Int?): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExerciseHistoryViewModel(exerciseId, appContainer.completedWorkouts(friendId), appContainer.exercisesRepository) }
        }
    }
}
