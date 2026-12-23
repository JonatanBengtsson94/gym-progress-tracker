package com.jonatanbengtsson.gymprogresstracker.ui.workout

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.appContainer
import com.jonatanbengtsson.gymprogresstracker.data.ActiveWorkout
import com.jonatanbengtsson.gymprogresstracker.data.ActiveWorkoutRepository
import com.jonatanbengtsson.gymprogresstracker.data.BeatenRecord
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.FinishedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.SetEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExerciseEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.beatenRecords
import com.jonatanbengtsson.gymprogresstracker.data.fitsTemplateName
import com.jonatanbengtsson.gymprogresstracker.data.toUncompletedEntries
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import kotlin.uuid.Uuid

data class WorkoutUiState(
    /** True until the saved workout has been read from disk. */
    val isLoadingWorkout: Boolean = false,
    /** When the workout was started, or null when it hasn't been. */
    val startedAt: Instant? = null,
    /** What the user named the workout, empty until they do. */
    val name: String = "",
    /** The exercises added to the workout, in the order they were added. */
    val workoutExercises: List<WorkoutExerciseEntry> = emptyList(),
    /** The exercises stored on the device, to pick from. */
    val exercises: List<Exercise> = emptyList(),
    /** The ids of the [exercises] that are the user's own, which can be renamed and deleted. */
    val ownExerciseIds: Set<Uuid> = emptySet(),
    /** True while the workout is being saved. */
    val isSaving: Boolean = false,
    /** Why the workout couldn't be saved last time. */
    @StringRes val saveErrorMessage: Int? = null,
    /** True once the workout has been saved and cleared to make way for the next one. */
    val isSaved: Boolean = false,
    /** The records the saved workout beat, until the user has dismissed them. */
    val beatenRecords: List<BeatenRecord> = emptyList()
) {
    /** How many sets saving would leave out for not being completed, or 0 when it would leave out every set. */
    val uncompletedSetsLeftOut: Int
        get() {
            val sets = workoutExercises.flatMap { it.sets }
            return if (sets.any { it.completed }) sets.count { !it.completed } else 0
        }
}

class WorkoutViewModel(
    private val exercisesRepository: ExercisesRepository,
    private val activeWorkoutRepository: ActiveWorkoutRepository,
    private val workoutsRepository: WorkoutsRepository,
    private val clock: Clock = Clock.systemUTC()
) : ViewModel() {

    var uiState by mutableStateOf(WorkoutUiState(isLoadingWorkout = true))
        private set

    /** Newest first, empty until they have been read from disk. */
    private var completedWorkouts: List<CompletedWorkout> = emptyList()

    init {
        // viewModelScope runs on Dispatchers.Main.immediate, so an edit reaches uiState before the next
        // keystroke arrives; the set text fields would drop input otherwise.
        viewModelScope.launch {
            activeWorkoutRepository.workout.filterNotNull().collect { workout ->
                uiState = uiState.copy(
                    isLoadingWorkout = false,
                    startedAt = workout.startedAt,
                    name = workout.name,
                    workoutExercises = workout.exercises
                )
            }
        }
        viewModelScope.launch {
            exercisesRepository.exercises.collect { exercises -> uiState = uiState.copy(exercises = exercises) }
        }
        viewModelScope.launch {
            exercisesRepository.ownExerciseIds.collect { ids -> uiState = uiState.copy(ownExerciseIds = ids) }
        }
        viewModelScope.launch {
            workoutsRepository.completedWorkouts.collect { completedWorkouts = it }
        }
        viewModelScope.launch { exercisesRepository.fetchGlobalIfNoneStored() }
    }

    /** Ignores names longer than a template name can be. */
    fun updateName(name: String) {
        if (!fitsTemplateName(name)) return
        activeWorkoutRepository.update { it.copy(name = name) }
    }

    /**
     * Adds [exercise] to the end of the workout, unless it's already in it. Its sets are those of the
     * latest completed workout with the exercise, uncompleted, or one empty set if there is none.
     */
    fun addExercise(exercise: Exercise) {
        val lastSets = completedWorkouts.firstNotNullOfOrNull { workout ->
            workout.exercises.find { it.exerciseId == exercise.id }?.sets
        }
        val entry = WorkoutExerciseEntry(exercise, lastSets?.toUncompletedEntries() ?: listOf(SetEntry()))
        updateExercises { exercises ->
            if (exercises.any { it.exercise.id == exercise.id }) exercises else exercises + entry
        }
    }

    /** Creates one of the user's own exercises named [name], unless there's one with that name already, and adds it. */
    fun createExercise(name: String) {
        viewModelScope.launch { exercisesRepository.create(name)?.let(::addExercise) }
    }

    /** Renames the user's own exercise [exerciseId], unless another exercise has the name. */
    fun renameExercise(exerciseId: Uuid, name: String) {
        viewModelScope.launch { exercisesRepository.rename(exerciseId, name) }
    }

    /** Deletes the user's own exercise [exerciseId]. The workout in progress keeps it if it has it. */
    fun deleteExercise(exerciseId: Uuid) {
        viewModelScope.launch { exercisesRepository.delete(exerciseId) }
    }

    fun removeExercise(exerciseId: Uuid) = updateExercises { exercises ->
        exercises.filter { it.exercise.id != exerciseId }
    }

    /** Adds an uncompleted set to the exercise, prefilled with its last set's weight and reps. */
    fun addSet(exerciseId: Uuid) = updateSets(exerciseId) { it.withAddedSet() }

    /** Toggles whether the set is completed. Ignored for a set that [SetEntry.canComplete] rules out. */
    fun toggleSetCompleted(exerciseId: Uuid, setIndex: Int) = updateSet(exerciseId, setIndex) { set ->
        if (set.completed || set.canComplete) set.copy(completed = !set.completed) else set
    }

    fun removeSet(exerciseId: Uuid, setIndex: Int) = updateSets(exerciseId) { sets ->
        sets.filterIndexed { index, _ -> index != setIndex }
    }

    /**
     * Changes the set's weight, and that of the exercise's other uncompleted sets if the set is uncompleted.
     * Ignores input that isn't a weight in kg with at most two decimals.
     */
    fun updateWeight(exerciseId: Uuid, setIndex: Int, weightKg: String) {
        if (!WEIGHT_INPUT.matches(weightKg)) return
        updateSetValue(exerciseId, setIndex) { it.copy(weightKg = weightKg) }
    }

    /**
     * Changes the set's reps, and those of the exercise's other uncompleted sets if the set is uncompleted.
     * Ignores input that isn't a whole number of reps. Reps that no longer allow completion un-complete the set.
     */
    fun updateReps(exerciseId: Uuid, setIndex: Int, reps: String) {
        if (!REPS_INPUT.matches(reps)) return
        updateSetValue(exerciseId, setIndex) { set ->
            val updated = set.copy(reps = reps)
            if (updated.canComplete) updated else updated.copy(completed = false)
        }
    }

    /** Applies [transform] to the set and, if it's uncompleted, to every other uncompleted set in the exercise. */
    private fun updateSetValue(exerciseId: Uuid, setIndex: Int, transform: (SetEntry) -> SetEntry) =
        updateSets(exerciseId) { sets ->
            val editsUncompleted = sets.getOrNull(setIndex)?.completed == false
            sets.mapIndexed { index, set ->
                if (index == setIndex || (editsUncompleted && !set.completed)) transform(set) else set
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

    private fun updateExercises(transform: (List<WorkoutExerciseEntry>) -> List<WorkoutExerciseEntry>) =
        activeWorkoutRepository.update { it.copy(exercises = transform(it.exercises)) }

    /** Throws away the workout in progress. */
    fun discardWorkout() = activeWorkoutRepository.update { ActiveWorkout() }

    /**
     * Saves the workout's completed sets on the device, as completed now, for syncing to the server
     * later, and clears the workout once it's saved. Sets that aren't completed are left out. A workout
     * changed while it's being saved is kept instead, so saving it again replaces the saved one.
     */
    fun saveWorkout() {
        if (uiState.isSaving) return
        activeWorkoutRepository.update { it.copy(workoutId = it.workoutId ?: Uuid.random()) }
        val workout = activeWorkoutRepository.workout.value ?: return
        val workoutId = workout.workoutId ?: return

        val exercises = workout.exercises.mapNotNull { entry ->
            val sets = entry.sets.filter { it.completed }.map { WorkoutSet(reps = it.reps.toInt(), weightGrams = it.weightGrams) }
            if (sets.isEmpty()) null else WorkoutExercise(entry.exercise.id, entry.exercise.name, sets)
        }
        val invalidMessage = when {
            workout.name.isBlank() -> R.string.workout_save_error_name
            exercises.isEmpty() -> R.string.workout_save_error_no_sets
            else -> null
        }
        uiState = uiState.copy(isSaving = invalidMessage == null, saveErrorMessage = invalidMessage)
        if (invalidMessage != null) return

        val completedAt = clock.instant()
        val finished = FinishedWorkout(
            name = workout.name.trim(),
            startedAt = workout.startedAt ?: completedAt,
            completedAt = completedAt,
            exercises = exercises
        )
        // The workout itself is among the completed ones if it has been saved before.
        val beatenRecords = exercises.beatenRecords(completedWorkouts.filter { it.id != workoutId })
        viewModelScope.launch {
            workoutsRepository.save(workoutId, finished)
            val cleared = activeWorkoutRepository.workout.value == workout
            if (cleared) activeWorkoutRepository.update { ActiveWorkout() }
            uiState = uiState.copy(
                isSaving = false,
                isSaved = cleared,
                beatenRecords = if (cleared) beatenRecords else emptyList()
            )
        }
    }

    fun dismissBeatenRecords() {
        uiState = uiState.copy(beatenRecords = emptyList())
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                WorkoutViewModel(appContainer.exercisesRepository, appContainer.activeWorkoutRepository, appContainer.workoutsRepository)
            }
        }
    }
}

/** What can be typed as a set's weight: kg with at most two decimals. */
internal val WEIGHT_INPUT = Regex("""\d{0,4}([.,]\d{0,2})?""")

/** What can be typed as a set's reps. The backend stores them as a uint8, so three digits is the most it can take. */
internal val REPS_INPUT = Regex("""\d{0,3}""")

/** The sets with an uncompleted one added, prefilled with the last set's weight and reps. */
internal fun List<SetEntry>.withAddedSet(): List<SetEntry> {
    val id = (maxOfOrNull { it.id } ?: -1) + 1
    return this + (lastOrNull()?.copy(completed = false, id = id) ?: SetEntry(id = id))
}
