package com.jonatanbengtsson.gymprogresstracker.ui.workout

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.AchievedSet
import com.jonatanbengtsson.gymprogresstracker.data.ActiveWorkout
import com.jonatanbengtsson.gymprogresstracker.data.BeatenRecord
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.FakeActiveWorkoutRepository
import com.jonatanbengtsson.gymprogresstracker.data.FakeExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.FakeWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.FinishedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.SetEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExerciseEntry
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class WorkoutViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val benchPress = Exercise(testId(2), "Bench Press (Barbell)")
    private val deadlift = Exercise(testId(3), "Deadlift")
    private val squat = Exercise(testId(1), "Squat (Barbell)")

    private val exercisesRepository = FakeExercisesRepository()
    private val activeWorkoutRepository = FakeActiveWorkoutRepository()
    private val workoutsRepository = FakeWorkoutsRepository()

    private val startedAt = Instant.parse("2026-10-04T17:00:00Z")
    private val now = Instant.parse("2026-10-04T18:00:00Z")

    // Created lazily so each test can set up the fakes first.
    private val viewModel by lazy {
        WorkoutViewModel(exercisesRepository, activeWorkoutRepository, workoutsRepository, Clock.fixed(now, ZoneOffset.UTC))
    }

    /** A workout named Push day with one completed and one uncompleted squat set, and a bench press set without reps. */
    private fun givenWorkoutToSave() {
        activeWorkoutRepository.workout.value = ActiveWorkout(
            startedAt = startedAt,
            name = " Push day ",
            exercises = listOf(
                WorkoutExerciseEntry(squat, listOf(SetEntry("102,5", "5", completed = true), SetEntry("105", "3", id = 1))),
                WorkoutExerciseEntry(benchPress, listOf(SetEntry("60")))
            )
        )
    }

    private fun givenSquatSets(vararg sets: SetEntry) {
        activeWorkoutRepository.workout.value = ActiveWorkout(exercises = listOf(WorkoutExerciseEntry(squat, sets.toList())))
    }

    private fun completedWorkout(n: Int, completedAt: Instant, vararg exercises: WorkoutExercise) =
        CompletedWorkout(testId(n), testId(10), "Leg day", completedAt.minusSeconds(3600), completedAt, exercises.toList())

    @Test
    fun `fetches the global exercises if none are stored yet`() {
        viewModel

        assertEquals(1, exercisesRepository.globalFetches)
    }

    @Test
    fun `shows the stored exercises`() {
        exercisesRepository.exercises.value = listOf(squat)
        viewModel

        exercisesRepository.exercises.value = listOf(benchPress, squat)

        assertEquals(WorkoutUiState(exercises = listOf(benchPress, squat)), viewModel.uiState)
    }

    @Test
    fun `added exercises are kept in the order they were added`() {
        viewModel.addExercise(squat)
        viewModel.addExercise(benchPress)

        assertEquals(listOf(squat, benchPress), workoutExercises())
    }

    @Test
    fun `adding an exercise that is already in the workout is ignored`() {
        viewModel.addExercise(squat)
        viewModel.addExercise(benchPress)
        viewModel.addExercise(squat)

        assertEquals(listOf(squat, benchPress), workoutExercises())
    }

    @Test
    fun `added exercises survive the stored exercises changing`() {
        viewModel.addExercise(squat)

        exercisesRepository.exercises.value = listOf(benchPress, squat)

        assertEquals(listOf(squat), workoutExercises())
    }

    @Test
    fun `a created exercise is added to the workout and can be picked from then on`() {
        viewModel.addExercise(squat)

        viewModel.createExercise("Zercher Squat")

        val created = Exercise(testId(100), "Zercher Squat")
        assertEquals(listOf(squat, created), workoutExercises())
        assertEquals(listOf(created), viewModel.uiState.exercises)
        assertEquals(setOf(created.id), viewModel.uiState.ownExerciseIds)
    }

    @Test
    fun `creating an exercise that already exists adds the existing one`() {
        exercisesRepository.exercises.value = listOf(squat)

        viewModel.createExercise("squat (barbell)")

        assertEquals(listOf(squat), workoutExercises())
    }

    @Test
    fun `exercises can be renamed, and deleted without leaving the workout`() {
        viewModel.createExercise("Zerchr Squat")
        val created = Exercise(testId(100), "Zerchr Squat")

        viewModel.renameExercise(created.id, "Zercher Squat")
        assertEquals(listOf(created.copy(name = "Zercher Squat")), viewModel.uiState.exercises)

        viewModel.deleteExercise(created.id)
        assertEquals(emptyList<Exercise>(), viewModel.uiState.exercises)
        assertEquals(listOf(created.id), workoutExercises().map { it.id })
    }

    @Test
    fun `removing an exercise keeps the others in order`() {
        viewModel.addExercise(squat)
        viewModel.addExercise(benchPress)
        viewModel.addExercise(deadlift)

        viewModel.removeExercise(benchPress.id)

        assertEquals(listOf(squat, deadlift), workoutExercises())
    }

    @Test
    fun `a removed exercise can be added again, starting over`() {
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")
        viewModel.removeExercise(squat.id)

        viewModel.addExercise(squat)

        assertEquals(listOf(SetEntry()), setsOf(squat))
    }

    @Test
    fun `an exercise has entered sets once any set has a value or is completed`() {
        assertFalse(WorkoutExerciseEntry(squat).hasEnteredSets)
        assertFalse(WorkoutExerciseEntry(squat, emptyList()).hasEnteredSets)
        assertTrue(WorkoutExerciseEntry(squat, listOf(SetEntry(), SetEntry(weightKg = "60"))).hasEnteredSets)
        assertTrue(WorkoutExerciseEntry(squat, listOf(SetEntry(reps = "5"))).hasEnteredSets)
    }

    @Test
    fun `renaming the workout saves the name`() {
        viewModel.updateName("Push day")

        assertEquals("Push day", viewModel.uiState.name)
        assertEquals(ActiveWorkout(name = "Push day"), activeWorkoutRepository.workout.value)
    }

    @Test
    fun `a name longer than a template name can be is ignored`() {
        viewModel.updateName("a".repeat(100))
        viewModel.updateName("a".repeat(101))

        assertEquals("a".repeat(100), viewModel.uiState.name)
    }

    @Test
    fun `a name's length counts characters, not UTF-16 units`() {
        // Each emoji is two UTF-16 units but one character to the backend.
        viewModel.updateName("💪".repeat(100))

        assertEquals("💪".repeat(100), viewModel.uiState.name)
    }

    @Test
    fun `the workout is loading until the saved one has been read`() {
        activeWorkoutRepository.workout.value = null

        assertTrue(viewModel.uiState.isLoadingWorkout)

        activeWorkoutRepository.workout.value = ActiveWorkout(startedAt, exercises = listOf(WorkoutExerciseEntry(squat, listOf(SetEntry(reps = "5")))))

        assertFalse(viewModel.uiState.isLoadingWorkout)
        assertEquals(startedAt, viewModel.uiState.startedAt)
        assertEquals(listOf(SetEntry(reps = "5")), setsOf(squat))
    }

    @Test
    fun `changes to the workout are saved and keep when it started`() {
        activeWorkoutRepository.workout.value = ActiveWorkout(startedAt)

        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")

        assertEquals(
            ActiveWorkout(startedAt, exercises = listOf(WorkoutExerciseEntry(squat, listOf(SetEntry(reps = "5"))))),
            activeWorkoutRepository.workout.value
        )
    }

    @Test
    fun `a workout discarded elsewhere is gone, but the exercises to pick from are kept`() {
        exercisesRepository.exercises.value = listOf(benchPress, squat)
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")

        activeWorkoutRepository.update { ActiveWorkout() }

        assertEquals(WorkoutUiState(exercises = listOf(benchPress, squat)), viewModel.uiState)
    }

    @Test
    fun `an added exercise is prefilled with its sets from the last workout that had it, uncompleted`() {
        workoutsRepository.completedWorkouts.value = listOf(
            completedWorkout(22, startedAt.minusSeconds(100), WorkoutExercise(benchPress.id, benchPress.name, listOf(WorkoutSet(8, 60_000)))),
            completedWorkout(
                21,
                startedAt.minusSeconds(200),
                WorkoutExercise(squat.id, squat.name, listOf(WorkoutSet(5, 102_500), WorkoutSet(12, 0)))
            ),
            completedWorkout(20, startedAt.minusSeconds(300), WorkoutExercise(squat.id, squat.name, listOf(WorkoutSet(3, 90_000))))
        )

        viewModel.addExercise(squat)

        val sets = setsOf(squat)
        assertEquals(listOf(5 to 102_500, 12 to 0), sets.map { it.reps.toInt() to it.weightGrams })
        assertEquals("", sets[1].weightKg)
        assertEquals(listOf(0, 1), sets.map { it.id })
        assertTrue(sets.none { it.completed })
    }

    @Test
    fun `an exercise that has never been completed starts with one empty set`() {
        workoutsRepository.completedWorkouts.value = listOf(
            completedWorkout(20, startedAt.minusSeconds(100), WorkoutExercise(benchPress.id, benchPress.name, listOf(WorkoutSet(8, 60_000))))
        )

        viewModel.addExercise(squat)

        assertEquals(listOf(SetEntry()), setsOf(squat))
    }

    @Test
    fun `adding a set copies the previous one`() {
        viewModel.addExercise(squat)
        viewModel.updateWeight(squat.id, 0, "100")
        viewModel.updateReps(squat.id, 0, "5")

        viewModel.addSet(squat.id)

        assertEquals(listOf(SetEntry("100", "5"), SetEntry("100", "5", id = 1)), setsOf(squat))
    }

    @Test
    fun `adding a set after removing them all starts empty`() {
        viewModel.addExercise(squat)
        viewModel.updateWeight(squat.id, 0, "100")
        viewModel.removeSet(squat.id, 0)

        viewModel.addSet(squat.id)

        assertEquals(listOf(SetEntry()), setsOf(squat))
    }

    @Test
    fun `removing a set keeps the others in order`() {
        givenSquatSets(SetEntry(reps = "5"), SetEntry(reps = "4", id = 1), SetEntry(reps = "3", id = 2))

        viewModel.removeSet(squat.id, 1)

        assertEquals(listOf(SetEntry(reps = "5"), SetEntry(reps = "3", id = 2)), setsOf(squat))
    }

    @Test
    fun `a set added after removing one gets an id no other set has`() {
        viewModel.addExercise(squat)
        viewModel.addSet(squat.id)
        viewModel.addSet(squat.id)
        viewModel.removeSet(squat.id, 0)

        viewModel.addSet(squat.id)

        assertEquals(listOf(1, 2, 3), setsOf(squat).map { it.id })
    }

    @Test
    fun `a set with reps can be completed and un-completed`() {
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")

        viewModel.toggleSetCompleted(squat.id, 0)
        assertEquals(SetEntry(reps = "5", completed = true), setsOf(squat).single())

        viewModel.toggleSetCompleted(squat.id, 0)
        assertEquals(SetEntry(reps = "5"), setsOf(squat).single())
    }

    @Test
    fun `a set without reps cannot be completed`() {
        viewModel.addExercise(squat)

        viewModel.toggleSetCompleted(squat.id, 0)
        assertEquals(SetEntry(), setsOf(squat).single())

        viewModel.updateReps(squat.id, 0, "0")
        viewModel.toggleSetCompleted(squat.id, 0)
        assertEquals(SetEntry(reps = "0"), setsOf(squat).single())
    }

    @Test
    fun `changing the reps of a completed set keeps it completed`() {
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")
        viewModel.toggleSetCompleted(squat.id, 0)

        viewModel.updateReps(squat.id, 0, "6")
        viewModel.updateWeight(squat.id, 0, "100")

        assertEquals(SetEntry("100", "6", completed = true), setsOf(squat).single())
    }

    @Test
    fun `clearing the reps of a completed set un-completes it`() {
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")
        viewModel.toggleSetCompleted(squat.id, 0)

        viewModel.updateReps(squat.id, 0, "")
        assertEquals(SetEntry(), setsOf(squat).single())

        viewModel.updateReps(squat.id, 0, "5")
        viewModel.toggleSetCompleted(squat.id, 0)
        viewModel.updateReps(squat.id, 0, "0")
        assertEquals(SetEntry(reps = "0"), setsOf(squat).single())
    }

    @Test
    fun `changing an uncompleted set changes the exercise's other uncompleted sets`() {
        givenSquatSets(
            SetEntry("100", "5", completed = true),
            SetEntry("100", "5", id = 1),
            SetEntry("90", "8", id = 2),
            SetEntry("80", "10", id = 3)
        )

        viewModel.updateWeight(squat.id, 2, "105")

        assertEquals(
            listOf(
                SetEntry("100", "5", completed = true),
                SetEntry("105", "5", id = 1),
                SetEntry("105", "8", id = 2),
                SetEntry("105", "10", id = 3)
            ),
            setsOf(squat)
        )

        viewModel.updateReps(squat.id, 1, "3")

        assertEquals(
            listOf(
                SetEntry("100", "5", completed = true),
                SetEntry("105", "3", id = 1),
                SetEntry("105", "3", id = 2),
                SetEntry("105", "3", id = 3)
            ),
            setsOf(squat)
        )
    }

    @Test
    fun `changing a completed set leaves the other sets alone`() {
        givenSquatSets(
            SetEntry("100", "5", completed = true),
            SetEntry("100", "5", completed = true, id = 1),
            SetEntry("100", "5", id = 2)
        )

        viewModel.updateWeight(squat.id, 0, "95")
        viewModel.updateReps(squat.id, 0, "4")

        assertEquals(
            listOf(
                SetEntry("95", "4", completed = true),
                SetEntry("100", "5", completed = true, id = 1),
                SetEntry("100", "5", id = 2)
            ),
            setsOf(squat)
        )
    }

    @Test
    fun `adding a set after a completed one starts uncompleted`() {
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "5")
        viewModel.toggleSetCompleted(squat.id, 0)

        viewModel.addSet(squat.id)

        assertEquals(listOf(SetEntry(reps = "5", completed = true), SetEntry(reps = "5", id = 1)), setsOf(squat))
    }

    @Test
    fun `an exercise is completed only when it has sets and all are completed`() {
        assertFalse(WorkoutExerciseEntry(squat, emptyList()).allSetsCompleted)
        assertFalse(WorkoutExerciseEntry(squat, listOf(SetEntry(reps = "5", completed = true), SetEntry(reps = "5"))).allSetsCompleted)
        assertTrue(WorkoutExerciseEntry(squat, listOf(SetEntry(reps = "5", completed = true))).allSetsCompleted)
    }

    @Test
    fun `set changes only affect the given exercise`() {
        viewModel.addExercise(squat)
        viewModel.addExercise(benchPress)

        viewModel.updateWeight(benchPress.id, 0, "60")
        viewModel.updateReps(benchPress.id, 0, "8")
        viewModel.addSet(benchPress.id)

        assertEquals(listOf(SetEntry()), setsOf(squat))
        assertEquals(listOf(SetEntry("60", "8"), SetEntry("60", "8", id = 1)), setsOf(benchPress))
    }

    @Test
    fun `weight accepts whole and decimal kg with a point or a comma`() {
        viewModel.addExercise(squat)

        for (weight in listOf("", "0", "100", "62.5", "62,5", "62,", "1.25", "1000")) {
            viewModel.updateWeight(squat.id, 0, weight)
            assertEquals(weight, setsOf(squat).single().weightKg)
        }
    }

    @Test
    fun `weight that isn't a kg value is ignored`() {
        viewModel.addExercise(squat)
        viewModel.updateWeight(squat.id, 0, "60")

        for (weight in listOf("abc", "-5", "1.255", "1,2,3", "6 0", "10000")) {
            viewModel.updateWeight(squat.id, 0, weight)
            assertEquals("60", setsOf(squat).single().weightKg)
        }
    }

    @Test
    fun `reps accept up to three digits only`() {
        viewModel.addExercise(squat)
        viewModel.updateReps(squat.id, 0, "12")

        for (reps in listOf("1.5", "-1", "abc", "1000")) {
            viewModel.updateReps(squat.id, 0, reps)
            assertEquals("12", setsOf(squat).single().reps)
        }

        viewModel.updateReps(squat.id, 0, "")
        assertEquals("", setsOf(squat).single().reps)
    }

    @Test
    fun `weight in grams is read from kg with a point or a comma`() {
        assertEquals(0, SetEntry(weightKg = "").weightGrams)
        assertEquals(0, SetEntry(weightKg = ".").weightGrams)
        assertEquals(100000, SetEntry(weightKg = "100").weightGrams)
        assertEquals(62500, SetEntry(weightKg = "62,5").weightGrams)
        assertEquals(62000, SetEntry(weightKg = "62,").weightGrams)
        assertEquals(1250, SetEntry(weightKg = "1.25").weightGrams)
        assertEquals(9999990, SetEntry(weightKg = "9999.99").weightGrams)
    }

    @Test
    fun `saving keeps the completed sets under the workout's name, completed now`() {
        givenWorkoutToSave()

        viewModel.saveWorkout()

        val (workoutId, workout) = workoutsRepository.saves.single()
        assertEquals(workoutId, activeWorkoutRepository.workout.value?.workoutId)
        assertEquals(
            FinishedWorkout(
                name = "Push day",
                startedAt = startedAt,
                completedAt = now,
                exercises = listOf(WorkoutExercise(squat.id, squat.name, listOf(WorkoutSet(reps = 5, weightGrams = 102500))))
            ),
            workout
        )
        assertTrue(viewModel.uiState.isSaving)
    }

    @Test
    fun `a saved workout is cleared`() {
        givenWorkoutToSave()
        viewModel.saveWorkout()

        workoutsRepository.saveDone.complete(Unit)

        assertEquals(ActiveWorkout(), activeWorkoutRepository.workout.value)
        assertTrue(viewModel.uiState.isSaved)
        assertFalse(viewModel.uiState.isSaving)
    }

    @Test
    fun `a saved workout that beat a record shows it until it's dismissed`() {
        val old = WorkoutSet(reps = 5, weightGrams = 100_000)
        workoutsRepository.completedWorkouts.value =
            listOf(completedWorkout(20, startedAt, WorkoutExercise(squat.id, squat.name, listOf(old))))
        givenWorkoutToSave()
        viewModel.saveWorkout()
        assertEquals(emptyList<BeatenRecord>(), viewModel.uiState.beatenRecords)

        workoutsRepository.saveDone.complete(Unit)
        assertEquals(
            listOf(BeatenRecord(squat.name, WorkoutSet(reps = 5, weightGrams = 102_500), AchievedSet(old, startedAt))),
            viewModel.uiState.beatenRecords
        )

        viewModel.dismissBeatenRecords()
        assertEquals(emptyList<BeatenRecord>(), viewModel.uiState.beatenRecords)
        assertTrue(viewModel.uiState.isSaved)
    }

    @Test
    fun `a workout saved again doesn't compete with what was saved of it before`() {
        fun squats(weightGrams: Int) = WorkoutExercise(squat.id, squat.name, listOf(WorkoutSet(reps = 5, weightGrams = weightGrams)))
        givenWorkoutToSave()
        activeWorkoutRepository.update { it.copy(workoutId = testId(21)) }
        workoutsRepository.completedWorkouts.value =
            listOf(completedWorkout(21, now, squats(102_500)), completedWorkout(20, startedAt, squats(100_000)))
        viewModel.saveWorkout()

        workoutsRepository.saveDone.complete(Unit)

        assertEquals(listOf(100_000), viewModel.uiState.beatenRecords.map { it.previous.set.weightGrams })
    }

    @Test
    fun `saving is ignored while a save is in flight`() {
        givenWorkoutToSave()
        viewModel.saveWorkout()

        viewModel.saveWorkout()

        assertEquals(1, workoutsRepository.saves.size)
    }

    @Test
    fun `a workout changed while it's being saved is kept, and saving it again reuses its id`() {
        givenWorkoutToSave()
        viewModel.saveWorkout()

        viewModel.updateReps(benchPress.id, 0, "8")
        workoutsRepository.saveDone.complete(Unit)

        assertEquals(listOf(SetEntry("60", "8")), setsOf(benchPress))
        assertFalse(viewModel.uiState.isSaved)
        assertFalse(viewModel.uiState.isSaving)

        viewModel.saveWorkout()

        assertEquals(1, workoutsRepository.saves.map { it.first }.distinct().size)
        assertEquals(2, workoutsRepository.saves.size)
    }

    @Test
    fun `saving leaves out the sets that aren't completed, unless none are`() {
        val completed = SetEntry(reps = "5", completed = true)
        fun leftOut(vararg sets: List<SetEntry>) =
            WorkoutUiState(workoutExercises = sets.mapIndexed { i, s -> WorkoutExerciseEntry(Exercise(testId(i), "$i"), s) }).uncompletedSetsLeftOut

        assertEquals(0, leftOut())
        assertEquals(0, leftOut(listOf(completed)))
        assertEquals(0, leftOut(listOf(SetEntry(), SetEntry(reps = "5"))))
        assertEquals(2, leftOut(listOf(completed, SetEntry(reps = "5")), listOf(SetEntry())))
    }

    @Test
    fun `discarding throws the workout away`() {
        givenWorkoutToSave()

        viewModel.discardWorkout()

        assertEquals(ActiveWorkout(), activeWorkoutRepository.workout.value)
        assertEquals(WorkoutUiState(), viewModel.uiState)
        assertEquals(emptyList<Any>(), workoutsRepository.saves)
    }

    @Test
    fun `an unnamed workout isn't saved`() {
        givenWorkoutToSave()
        activeWorkoutRepository.update { it.copy(name = " ") }

        viewModel.saveWorkout()

        assertEquals(emptyList<Any>(), workoutsRepository.saves)
        assertEquals(R.string.workout_save_error_name, viewModel.uiState.saveErrorMessage)
        assertFalse(viewModel.uiState.isSaving)
    }

    @Test
    fun `a workout without completed sets isn't saved`() {
        givenWorkoutToSave()
        viewModel.toggleSetCompleted(squat.id, 0)

        viewModel.saveWorkout()

        assertEquals(emptyList<Any>(), workoutsRepository.saves)
        assertEquals(R.string.workout_save_error_no_sets, viewModel.uiState.saveErrorMessage)
    }

    @Test
    fun `saving again clears the last error`() {
        givenWorkoutToSave()
        activeWorkoutRepository.update { it.copy(name = "") }
        viewModel.saveWorkout()
        viewModel.updateName("Push day")

        viewModel.saveWorkout()

        assertEquals(null, viewModel.uiState.saveErrorMessage)
        assertTrue(viewModel.uiState.isSaving)
    }

    private fun workoutExercises() = viewModel.uiState.workoutExercises.map { it.exercise }

    private fun setsOf(exercise: Exercise) =
        viewModel.uiState.workoutExercises.single { it.exercise == exercise }.sets
}
