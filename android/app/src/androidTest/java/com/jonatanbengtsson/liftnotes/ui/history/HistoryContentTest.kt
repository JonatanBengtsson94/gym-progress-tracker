package com.jonatanbengtsson.liftnotes.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.CompletedWorkout
import com.jonatanbengtsson.liftnotes.data.WorkoutExercise
import com.jonatanbengtsson.liftnotes.data.WorkoutSet
import com.jonatanbengtsson.liftnotes.data.testId
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class HistoryContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val legDay = CompletedWorkout(
        id = testId(21),
        templateId = testId(11),
        name = "Leg Day",
        startedAt = Instant.parse("2024-05-09T09:00:00Z"),
        completedAt = Instant.parse("2024-05-09T10:02:03Z"),
        exercises = emptyList()
    )
    private val pushDay = CompletedWorkout(
        id = testId(20),
        templateId = testId(10),
        name = "Push Day",
        startedAt = Instant.parse("2024-05-08T09:00:00Z"),
        completedAt = Instant.parse("2024-05-08T09:45:00Z"),
        exercises = listOf(
            WorkoutExercise(testId(1), "Bench Press", listOf(WorkoutSet(8, 60_000))),
            WorkoutExercise(testId(2), "Dips", listOf(WorkoutSet(12, 0)))
        )
    )

    private val emptyText = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.history_empty)

    private val clickedWorkouts = mutableListOf<Uuid>()

    private fun setContent(uiState: HistoryUiState) {
        composeRule.setContent {
            LiftnotesTheme { HistoryContent(uiState = uiState, onWorkoutClick = { clickedWorkouts += it }) }
        }
    }

    @Test
    fun workoutsAreListedInOrderWithTheirDateAndDuration() {
        setContent(HistoryUiState(workouts = listOf(legDay, pushDay)))

        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()).format(legDay.completedAt)
        composeRule.onNodeWithText("$date · 1:02:03").assertIsDisplayed()
        val legDayTop = composeRule.onNodeWithText("Leg Day").getUnclippedBoundsInRoot().top
        val pushDayTop = composeRule.onNodeWithText("Push Day").getUnclippedBoundsInRoot().top
        assertTrue(legDayTop < pushDayTop)
        composeRule.onNodeWithText(emptyText).assertDoesNotExist()
    }

    @Test
    fun tappingAWorkoutOpensIt() {
        setContent(HistoryUiState(workouts = listOf(legDay, pushDay)))

        composeRule.onNodeWithText("Push Day").performClick()

        assertEquals(listOf(pushDay.id), clickedWorkouts)
    }

    @Test
    fun expandingAWorkoutListsItsExercisesWithoutOpeningIt() {
        setContent(HistoryUiState(workouts = listOf(legDay, pushDay)))
        composeRule.onNodeWithText("Bench Press").assertDoesNotExist()

        composeRule.onNodeWithText("2 exercises").performClick()

        composeRule.onNodeWithText("Bench Press").assertIsDisplayed()
        composeRule.onNodeWithText("Dips").assertIsDisplayed()
        assertEquals(emptyList<Uuid>(), clickedWorkouts)
    }

    @Test
    fun aSingleExerciseIsShownWithoutExpanding() {
        setContent(HistoryUiState(workouts = listOf(pushDay.copy(exercises = pushDay.exercises.take(1)))))

        composeRule.onNodeWithText("Bench Press", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 exercise").assertDoesNotExist()
    }

    @Test
    fun withoutWorkoutsItSaysSo() {
        setContent(HistoryUiState(workouts = emptyList()))

        composeRule.onNodeWithText(emptyText).assertIsDisplayed()
    }

    @Test
    fun nothingIsSaidUntilTheWorkoutsHaveBeenRead() {
        setContent(HistoryUiState(workouts = null))

        composeRule.onNodeWithText(emptyText).assertDoesNotExist()
    }
}
