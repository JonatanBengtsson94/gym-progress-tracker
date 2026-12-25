package com.jonatanbengtsson.gymprogresstracker.ui.history

import android.text.format.DateFormat
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutExercise
import com.jonatanbengtsson.gymprogresstracker.data.WorkoutSet
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class WorkoutDetailsContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val noExercisesText = context.getString(R.string.workout_details_no_exercises)

    private val pushDay = CompletedWorkout(
        id = testId(20),
        templateId = testId(10),
        name = "Push Day",
        startedAt = Instant.parse("2024-05-08T09:00:00Z"),
        completedAt = Instant.parse("2024-05-08T10:02:03Z"),
        exercises = listOf(
            WorkoutExercise(testId(1), "Bench Press", listOf(WorkoutSet(reps = 8, weightGrams = 62_500))),
            WorkoutExercise(testId(2), "Dips", listOf(WorkoutSet(reps = 12, weightGrams = 0)))
        )
    )

    private var backs = 0
    private val clickedExercises = mutableListOf<Uuid>()

    private var edits = 0
    private var deletes = 0

    private fun setContent(workout: CompletedWorkout?, canChange: Boolean = true, recordIndexes: Map<Uuid, Set<Int>> = emptyMap()) {
        composeRule.setContent {
            GymProgressTrackerTheme {
                WorkoutDetailsContent(
                    uiState = WorkoutDetailsUiState(workout, recordIndexes),
                    canChange = canChange,
                    onBack = { backs++ },
                    onEdit = { edits++ },
                    onDelete = { deletes++ },
                    onExerciseClick = { clickedExercises += it }
                )
            }
        }
    }

    @Test
    fun theNameDateAndTimesAreShown() {
        setContent(pushDay)

        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withZone(ZoneId.systemDefault()).format(pushDay.completedAt)
        val timeFormat = DateFormat.getTimeFormat(context)
        val start = timeFormat.format(Date.from(pushDay.startedAt))
        val end = timeFormat.format(Date.from(pushDay.completedAt))
        composeRule.onNodeWithText("Push Day").assertIsDisplayed()
        composeRule.onNodeWithText(date).assertIsDisplayed()
        composeRule.onNodeWithText("$start – $end · 1:02:03").assertIsDisplayed()
    }

    @Test
    fun theExercisesAreShownWithTheirSets() {
        setContent(pushDay)

        for (text in listOf("Bench Press", "62.5", "8", "Dips", "0", "12")) {
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        composeRule.onNodeWithText(noExercisesText).assertDoesNotExist()
    }

    @Test
    fun onlySetsThatBeatARecordAreMarked() {
        val sets = listOf(WorkoutSet(reps = 8, weightGrams = 60_000), WorkoutSet(reps = 8, weightGrams = 62_500))
        val workout = pushDay.copy(exercises = listOf(WorkoutExercise(testId(1), "Bench Press", sets)))
        setContent(workout, recordIndexes = mapOf(testId(1) to setOf(1)))

        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_set_record, 2)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_set_record, 1)).assertDoesNotExist()
    }

    @Test
    fun tappingAnExercisesNameOpensIt() {
        setContent(pushDay)

        composeRule.onNodeWithText("Dips").performClick()

        assertEquals(listOf(testId(2)), clickedExercises)
    }

    @Test
    fun withoutExercisesItSaysSo() {
        setContent(pushDay.copy(exercises = emptyList()))

        composeRule.onNodeWithText(noExercisesText).assertIsDisplayed()
    }

    @Test
    fun aMissingWorkoutIsSaidToBeDeleted() {
        composeRule.setContent {
            GymProgressTrackerTheme {
                WorkoutDetailsContent(
                    uiState = WorkoutDetailsUiState(isMissing = true),
                    canChange = false,
                    onBack = {},
                    onEdit = {},
                    onDelete = {},
                    onExerciseClick = {}
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.workout_details_missing)).assertIsDisplayed()
    }

    @Test
    fun theBackButtonWorksBeforeTheWorkoutHasBeenRead() {
        setContent(workout = null)

        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_details_back)).performClick()

        assertEquals(1, backs)
    }

    @Test
    fun theWorkoutCanBeEdited() {
        setContent(pushDay)

        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_details_edit)).performClick()

        assertEquals(1, edits)
    }

    @Test
    fun deletingTheWorkoutIsConfirmedFirst() {
        setContent(pushDay)
        val delete = composeRule.onNodeWithContentDescription(context.getString(R.string.workout_details_delete))

        delete.performClick()
        composeRule.onNodeWithText(context.getString(R.string.delete_workout_cancel)).performClick()
        assertEquals(0, deletes)

        delete.performClick()
        composeRule.onNodeWithText(context.getString(R.string.delete_workout_confirm)).performClick()
        assertEquals(1, deletes)
    }

    @Test
    fun aFriendsWorkoutCantBeEditedOrDeleted() {
        setContent(pushDay, canChange = false)

        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_details_edit)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_details_delete)).assertDoesNotExist()
    }
}
