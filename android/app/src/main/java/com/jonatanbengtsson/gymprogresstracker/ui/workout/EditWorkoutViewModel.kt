package com.jonatanbengtsson.gymprogresstracker.ui.workout

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.SetEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExerciseEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.toUncompletedEntries
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.uuid.Uuid

data class EditWorkoutUiState(
    /** True until the workout has been read from disk. */
    val isLoading: Boolean = false,
    val name: String = "",
    /** The workout's exercises as edited so far. */
    val workoutExercises: List<WorkoutExerciseEntry> = emptyList(),
    /** The workout's exercises as they are saved. */
    val savedExercises: List<WorkoutExerciseEntry> = emptyList(),
    val startedAt: Instant? = null,
    val completedAt: Instant? = null,
    /** When the workout started and ended as it is saved. */
    val savedStartedAt: Instant? = null,
    val savedCompletedAt: Instant? = null,
    /** The exercises stored on the device, to pick from. */
    val exercises: List<Exercise> = emptyList(),
    /** The ids of the [exercises] that are the user's own, which can be renamed and deleted. */
    val ownExerciseIds: Set<Uuid> = emptySet(),
    val isSaving: Boolean = false,
    /** Why the workout couldn't be saved last time. */
    @StringRes val saveErrorMessage: Int? = null,
    val isSaved: Boolean = false
) {
    val hasChanges: Boolean
        get() = workoutExercises != savedExercises || startedAt != savedStartedAt || completedAt != savedCompletedAt
}

/** Edits the times, exercises and sets of the user's completed workout [workoutId]. Nothing is changed until [save]. */
class EditWorkoutViewModel(
    private val workoutId: Uuid,
    private val workoutsRepository: WorkoutsRepository,
    private val exercisesRepository: ExercisesRepository,
    private val clock: Clock = Clock.systemDefaultZone()
) : ViewModel() {

    var uiState by mutableStateOf(EditWorkoutUiState(isLoading = true))
        private set

    init {
        viewModelScope.launch {
            val workout = workoutsRepository.completedWorkouts
                .mapNotNull { workouts -> workouts.find { it.id == workoutId } }
                .first()
            val entries = workout.exercises.map {
                WorkoutExerciseEntry(Exercise(it.exerciseId, it.name), it.sets.toUncompletedEntries())
            }
            uiState = uiState.copy(
                isLoading = false,
                name = workout.name,
                workoutExercises = entries,
                savedExercises = entries,
                startedAt = workout.startedAt,
                completedAt = workout.completedAt,
                savedStartedAt = workout.startedAt,
                savedCompletedAt = workout.completedAt
            )
        }
        viewModelScope.launch {
            exercisesRepository.exercises.collect { exercises ->
                uiState = uiState.copy(
                    exercises = exercises,
                    workoutExercises = uiState.workoutExercises.withNamesFrom(exercises),
                    savedExercises = uiState.savedExercises.withNamesFrom(exercises)
                )
            }
        }
        viewModelScope.launch {
            exercisesRepository.ownExerciseIds.collect { ids -> uiState = uiState.copy(ownExerciseIds = ids) }
        }
    }

    /** The entries with their exercises named as in [exercises]. One that isn't there, as when it's deleted, keeps its name. */
    private fun List<WorkoutExerciseEntry>.withNamesFrom(exercises: List<Exercise>): List<WorkoutExerciseEntry> =
        map { entry -> exercises.find { it.id == entry.exercise.id }?.let { entry.copy(exercise = it) } ?: entry }

    /** Moves the start to [time] on the day the workout started. */
    fun updateStartTime(time: LocalTime) {
        val startedAt = uiState.startedAt?.atZone(clock.zone) ?: return
        if (uiState.isSaving || startedAt.isAt(time)) return
        uiState = uiState.copy(startedAt = startedAt.with(time).toInstant())
    }

    /** Moves the end to the first [time] after the start, which is the next day for a workout past midnight. */
    fun updateEndTime(time: LocalTime) {
        val startedAt = uiState.startedAt?.atZone(clock.zone) ?: return
        val completedAt = uiState.completedAt?.atZone(clock.zone) ?: return
        if (uiState.isSaving || completedAt.isAt(time)) return
        val sameDay = startedAt.with(time)
        uiState = uiState.copy(completedAt = (if (sameDay.isAfter(startedAt)) sameDay else sameDay.plusDays(1)).toInstant())
    }

    /** True if it's [time] to the minute, which is all that can be picked. */
    private fun ZonedDateTime.isAt(time: LocalTime) = toLocalTime().truncatedTo(ChronoUnit.MINUTES) == time

    /** Adds [exercise] with one empty set to the end of the workout, unless it's already in it. */
    fun addExercise(exercise: Exercise) = updateExercises { exercises ->
        if (exercises.any { it.exercise.id == exercise.id }) exercises else exercises + WorkoutExerciseEntry(exercise)
    }

    /** Creates one of the user's own exercises named [name], unless there's one with that name already, and adds it. */
    fun createExercise(name: String) {
        viewModelScope.launch { exercisesRepository.create(name)?.let(::addExercise) }
    }

    /** Renames the user's own exercise [exerciseId], unless another exercise has the name. */
    fun renameExercise(exerciseId: Uuid, name: String) {
        viewModelScope.launch { exercisesRepository.rename(exerciseId, name) }
    }

    /** Deletes the user's own exercise [exerciseId]. The workout keeps it if it has it. */
    fun deleteExercise(exerciseId: Uuid) {
        val isInWorkout = uiState.workoutExercises.any { it.exercise.id == exerciseId }
        viewModelScope.launch { exercisesRepository.delete(exerciseId, isInUnsavedWorkout = isInWorkout) }
    }

    fun removeExercise(exerciseId: Uuid) = updateExercises { exercises ->
        exercises.filter { it.exercise.id != exerciseId }
    }

    /** Adds a set to the exercise, prefilled with its last set's weight and reps. */
    fun addSet(exerciseId: Uuid) = updateSets(exerciseId) { it.withAddedSet() }

    fun removeSet(exerciseId: Uuid, setIndex: Int) = updateSets(exerciseId) { sets ->
        sets.filterIndexed { index, _ -> index != setIndex }
    }

    /** Ignores input that isn't a weight in kg with at most two decimals. */
    fun updateWeight(exerciseId: Uuid, setIndex: Int, weightKg: String) {
        if (WEIGHT_INPUT.matches(weightKg)) updateSet(exerciseId, setIndex) { it.copy(weightKg = weightKg) }
    }

    /** Ignores input that isn't a whole number of reps. */
    fun updateReps(exerciseId: Uuid, setIndex: Int, reps: String) {
        if (REPS_INPUT.matches(reps)) updateSet(exerciseId, setIndex) { it.copy(reps = reps) }
    }

    /**
     * Saves the workout on the device, for syncing to the server later. It has to end after it started, and
     * not in the future. Every set needs at least one rep, and the workout at least one set. Exercises
     * without sets are left out.
     */
    fun save() {
        if (uiState.isLoading || uiState.isSaving) return
        val startedAt = uiState.startedAt ?: return
        val completedAt = uiState.completedAt ?: return
        val exercises = uiState.workoutExercises.filter { it.sets.isNotEmpty() }
        val invalidMessage = when {
            exercises.isEmpty() -> R.string.edit_workout_error_no_sets
            exercises.any { entry -> entry.sets.any { !it.canComplete } } -> R.string.edit_workout_error_reps
            startedAt > completedAt -> R.string.edit_workout_error_end_before_start
            completedAt != uiState.savedCompletedAt && completedAt > clock.instant() -> R.string.edit_workout_error_future
            else -> null
        }
        uiState = uiState.copy(isSaving = invalidMessage == null, saveErrorMessage = invalidMessage)
        if (invalidMessage != null) return

        viewModelScope.launch {
            if (uiState.hasChanges) {
                workoutsRepository.edit(
                    workoutId,
                    startedAt,
                    completedAt,
                    exercises.map { (exercise, sets) ->
                        WorkoutExercise(exercise.id, exercise.name, sets.map { WorkoutSet(it.reps.toInt(), it.weightGrams) })
                    }
                )
            }
            uiState = uiState.copy(isSaving = false, isSaved = true)
        }
    }

    private fun updateSet(exerciseId: Uuid, setIndex: Int, transform: (SetEntry) -> SetEntry) =
        updateSets(exerciseId) { sets ->
            sets.mapIndexed { index, set -> if (index == setIndex) transform(set) else set }
        }

    private fun updateSets(exerciseId: Uuid, transform: (List<SetEntry>) -> List<SetEntry>) =
        updateExercises { exercises ->
            exercises.map { entry ->
                if (entry.exercise.id == exerciseId) entry.copy(sets = transform(entry.sets)) else entry
            }
        }

    private fun updateExercises(transform: (List<WorkoutExerciseEntry>) -> List<WorkoutExerciseEntry>) {
        if (uiState.isSaving) return
        uiState = uiState.copy(workoutExercises = transform(uiState.workoutExercises))
    }

    companion object {
        fun factory(workoutId: Uuid): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditWorkoutViewModel(workoutId, appContainer.workoutsRepository, appContainer.exercisesRepository) }
        }
    }
}
