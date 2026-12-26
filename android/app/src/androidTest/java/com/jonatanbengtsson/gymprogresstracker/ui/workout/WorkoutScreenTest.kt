package com.jonatanbengtsson.gymprogresstracker.ui.workout

import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.ActiveWorkout
import com.jonatanbengtsson.gymprogresstracker.data.ActiveWorkoutRepository
import com.jonatanbengtsson.gymprogresstracker.data.ApiResult
import com.jonatanbengtsson.gymprogresstracker.data.ApiWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.Exercise
import com.jonatanbengtsson.gymprogresstracker.data.ExercisesRepository
import com.jonatanbengtsson.gymprogresstracker.data.FinishedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.data.RoomPendingWorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.RoomTemplatesRepository
import com.jonatanbengtsson.gymprogresstracker.data.SyncResult
import com.jonatanbengtsson.gymprogresstracker.data.TemplatesApi
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsApi
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutsRepository
import com.jonatanbengtsson.gymprogresstracker.data.local.GymDatabase
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.navigation.Screen
import com.jonatanbengtsson.gymprogresstracker.ui.start.StartWorkoutScreen
import com.jonatanbengtsson.gymprogresstracker.ui.start.StartWorkoutViewModel
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

/**
 * Drives the real start and workout screens, navigating between them like AppNavigation, over one
 * workout in progress and the real templates and saved workouts repositories on an in-memory database.
 */
@RunWith(AndroidJUnit4::class)
class WorkoutScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeActiveWorkoutRepository : ActiveWorkoutRepository {
        override val workout = MutableStateFlow<ActiveWorkout?>(ActiveWorkout())

        override fun update(transform: (ActiveWorkout) -> ActiveWorkout) {
            workout.update { it?.let(transform) }
        }
    }

    private val squat = Exercise(testId(1), "Squat (Barbell)")

    private lateinit var database: GymDatabase
    private lateinit var workoutsRepository: WorkoutsRepository
    private lateinit var workoutViewModel: WorkoutViewModel

    @Before
    fun setUp() {
        val activeWorkoutRepository = FakeActiveWorkoutRepository()
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java).build()
        val pendingWorkoutsRepository = RoomPendingWorkoutsRepository(database.pendingWorkoutDao())
        // Offline, so whatever is saved stays waiting to sync.
        val templatesApi = object : TemplatesApi {
            override suspend fun getTemplates() = ApiResult.NetworkError
            override suspend fun putTemplate(templateId: Uuid, name: String) = ApiResult.NetworkError
        }
        val workoutsApi = object : WorkoutsApi {
            override suspend fun getWorkouts() = ApiResult.NetworkError
            override suspend fun getWorkoutsOf(userIds: Collection<Int>, until: Instant?, limit: Int?) = ApiResult.NetworkError
            override suspend fun putWorkout(workoutId: Uuid, templateId: Uuid, workout: FinishedWorkout) = ApiResult.NetworkError
            override suspend fun deleteWorkout(workoutId: Uuid) = ApiResult.NetworkError
        }
        val templatesRepository = RoomTemplatesRepository(templatesApi, database.templateDao(), database.workoutDao(), pendingWorkoutsRepository)
        workoutsRepository =
            ApiWorkoutsRepository(workoutsApi, templatesApi, pendingWorkoutsRepository, templatesRepository, database.workoutDao())
        val exercisesRepository = object : ExercisesRepository {
            override val exercises = MutableStateFlow(emptyList<Exercise>())
            override suspend fun create(name: String) = null
            override val ownExerciseIds = MutableStateFlow(emptySet<Uuid>())
            override val pendingCount = MutableStateFlow(0)
            override suspend fun rename(exerciseId: Uuid, name: String) {}
            override suspend fun delete(exerciseId: Uuid, isInUnsavedWorkout: Boolean) {}
            override suspend fun sendChanges() = SyncResult.Success
            override suspend fun fetchGlobalIfNoneStored() {}
            override suspend fun refresh() = RefreshResult.Success
        }
        // On the main thread, like viewModel() would, since both update their state as they start.
        val startWorkoutViewModel = composeRule.runOnUiThread {
            StartWorkoutViewModel(templatesRepository, activeWorkoutRepository)
        }
        workoutViewModel = composeRule.runOnUiThread {
            WorkoutViewModel(exercisesRepository, activeWorkoutRepository, workoutsRepository)
        }

        composeRule.setContent {
            GymProgressTrackerTheme {
                val backStack = remember { mutableStateListOf<NavKey>(Screen.StartWorkout, Screen.Workout) }
                NavDisplay(
                    backStack = backStack,
                    entryProvider = entryProvider {
                        entry<Screen.StartWorkout> {
                            StartWorkoutScreen(
                                onStartNewWorkout = { backStack.add(Screen.Workout) },
                                onContinueWorkout = { backStack.add(Screen.Workout) },
                                onStartFromTemplate = {},
                                viewModel = startWorkoutViewModel
                            )
                        }
                        entry<Screen.Workout> {
                            WorkoutScreen(
                                onWorkoutSaved = { backStack.remove(Screen.Workout) },
                                onWorkoutDiscarded = { backStack.remove(Screen.Workout) },
                                onExerciseClick = {},
                                viewModel = workoutViewModel
                            )
                        }
                    }
                )
            }
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun str(@StringRes id: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun addSquat() = composeRule.runOnIdle { workoutViewModel.addExercise(squat) }

    @Test
    fun aSavedWorkoutReturnsToTheStartScreenWithNothingInProgress() {
        composeRule.runOnIdle {
            workoutViewModel.updateName("Leg day")
            workoutViewModel.addExercise(squat)
            workoutViewModel.updateReps(squat.id, 0, "5")
            workoutViewModel.toggleSetCompleted(squat.id, 0)
        }

        composeRule.onNodeWithText(str(R.string.workout_save)).performClick()

        // Room saves off the main thread, which the test doesn't wait for by itself.
        composeRule.waitUntil { composeRule.onAllNodesWithText(str(R.string.start_workout_new)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText(str(R.string.start_workout_new)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.start_workout_continue)).assertDoesNotExist()
    }

    @Test
    fun aSavedWorkoutThatBeatARecordCongratulatesBeforeReturningToTheStartScreen() {
        val completedAt = Instant.parse("2026-10-04T12:00:00Z")
        val oldSquats = WorkoutExercise(squat.id, squat.name, listOf(WorkoutSet(reps = 3, weightGrams = 100_000)))
        runBlocking {
            workoutsRepository.save(testId(20), FinishedWorkout("Leg day", completedAt.minusSeconds(3600), completedAt, listOf(oldSquats)))
        }
        // An added exercise gets the sets of the last workout with it once the view model has read that from Room.
        composeRule.waitUntil {
            composeRule.runOnIdle {
                workoutViewModel.removeExercise(squat.id)
                workoutViewModel.addExercise(squat)
                workoutViewModel.uiState.workoutExercises.single().sets.single().reps == "3"
            }
        }
        composeRule.runOnIdle {
            workoutViewModel.updateName("Leg day")
            workoutViewModel.updateWeight(squat.id, 0, "110")
            workoutViewModel.toggleSetCompleted(squat.id, 0)
        }

        composeRule.onNodeWithText(str(R.string.workout_save)).performClick()

        composeRule.waitUntil { composeRule.onAllNodesWithText(str(R.string.beaten_records_title)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("110 kg × 3").assertIsDisplayed()
        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()).format(completedAt)
        composeRule.onNodeWithText("Old record: 100 kg × 3, $date").assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.beaten_records_close)).performClick()
        composeRule.onNodeWithText(str(R.string.start_workout_new)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.beaten_records_title)).assertDoesNotExist()
    }

    @Test
    fun aWorkoutSavedOfflineUnderANewNameShowsAsATemplate() {
        composeRule.runOnIdle {
            workoutViewModel.updateName("Leg day")
            workoutViewModel.addExercise(squat)
            workoutViewModel.updateReps(squat.id, 0, "5")
            workoutViewModel.toggleSetCompleted(squat.id, 0)
        }

        composeRule.onNodeWithText(str(R.string.workout_save)).performClick()

        composeRule.waitUntil { composeRule.onAllNodesWithText("Leg day").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Leg day").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.start_workout_no_templates)).assertDoesNotExist()
    }

    @Test
    fun leavingAWorkoutInProgressOffersToContinueIt() {
        addSquat()

        Espresso.pressBack()

        composeRule.onNodeWithText(str(R.string.start_workout_new)).assertDoesNotExist()
        composeRule.onNodeWithText(str(R.string.start_workout_continue)).performClick()
        composeRule.onNodeWithText(squat.name).assertIsDisplayed()
    }

    @Test
    fun startingANewWorkoutShowsHowLongItHasRun() {
        Espresso.pressBack()

        composeRule.onNodeWithText(str(R.string.start_workout_new)).performClick()

        composeRule.onNodeWithText("0:0", substring = true).assertIsDisplayed()
    }

    @Test
    fun leavingAnEmptyWorkoutStartsAfreshNextTime() {
        Espresso.pressBack()

        composeRule.onNodeWithText(str(R.string.start_workout_continue)).assertDoesNotExist()
        composeRule.onNodeWithText(str(R.string.start_workout_new)).assertIsDisplayed()
    }

    @Test
    fun discardingFromTheWorkoutReturnsToTheStartScreenWithNothingInProgress() {
        addSquat()

        composeRule.onNodeWithText(str(R.string.discard_workout)).performClick()
        composeRule.onNode(hasText(str(R.string.discard_workout_confirm)) and hasAnyAncestor(isDialog())).performClick()

        composeRule.onNodeWithText(str(R.string.start_workout_continue)).assertDoesNotExist()
        composeRule.onNodeWithText(str(R.string.start_workout_new)).performClick()
        composeRule.onNodeWithText(squat.name).assertDoesNotExist()
    }

    @Test
    fun aDiscardedWorkoutIsGone() {
        addSquat()
        Espresso.pressBack()

        composeRule.onNodeWithText(str(R.string.discard_workout)).performClick()
        composeRule.onNode(hasText(str(R.string.discard_workout_confirm)) and hasAnyAncestor(isDialog())).performClick()
        composeRule.onNodeWithText(str(R.string.start_workout_new)).performClick()

        composeRule.onNodeWithText(squat.name).assertDoesNotExist()
    }
}
