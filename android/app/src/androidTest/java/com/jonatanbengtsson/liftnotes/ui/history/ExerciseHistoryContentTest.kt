package com.jonatanbengtsson.liftnotes.ui.history

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.liftnotes.R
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
class ExerciseHistoryContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val pushDay = ExercisePerformance(
        workoutId = testId(21),
        workoutName = "Push Day",
        completedAt = Instant.parse("2024-05-09T10:00:00Z"),
        sets = listOf(WorkoutSet(reps = 8, weightGrams = 62_500))
    )
    private val chestDay = ExercisePerformance(
        workoutId = testId(20),
        workoutName = "Chest Day",
        completedAt = Instant.parse("2024-05-01T10:00:00Z"),
        sets = listOf(WorkoutSet(reps = 10, weightGrams = 60_000))
    )

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val emptyText = context.getString(R.string.exercise_history_empty)

    private var backs = 0
    private val openedWorkouts = mutableListOf<Uuid>()

    private fun setContent(performances: List<ExercisePerformance>?) {
        composeRule.setContent {
            LiftnotesTheme {
                ExerciseHistoryContent(
                    uiState = ExerciseHistoryUiState("Bench Press", performances),
                    onBack = { backs++ },
                    onWorkoutClick = { openedWorkouts += it }
                )
            }
        }
    }

    @Test
    fun theSetsAreShownByWorkoutInOrder() {
        setContent(listOf(pushDay, chestDay))

        val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
        val texts = listOf(
            "Bench Press",
            "Push Day", dateFormatter.format(pushDay.completedAt), "62.5",
            "Chest Day", dateFormatter.format(chestDay.completedAt), "60"
        )

        val tops = texts.map { composeRule.onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot().top }
        assertTrue(tops.zipWithNext().all { (above, below) -> above < below })
        composeRule.onNodeWithText("8").assertIsDisplayed()
        composeRule.onNodeWithText("10").assertIsDisplayed()
        composeRule.onNodeWithText(emptyText).assertDoesNotExist()
    }

    @Test
    fun tappingAWorkoutOpensIt() {
        setContent(listOf(pushDay, chestDay))

        composeRule.onNodeWithText("Chest Day").performClick()

        assertEquals(listOf(chestDay.workoutId), openedWorkouts)
    }

    @Test
    fun setsThatBeatARecordHaveATrophy() {
        setContent(listOf(pushDay.copy(recordIndexes = setOf(0)), chestDay))

        composeRule.onNodeWithContentDescription(context.getString(R.string.workout_set_record, 1)).assertIsDisplayed()
    }

    @Test
    fun theRecordsTabShowsTheHeaviestWeightForEachNumberOfRepsAndItsDate() {
        setContent(listOf(pushDay, chestDay))

        composeRule.onNodeWithText(context.getString(R.string.exercise_history_tab_records)).performClick()

        composeRule.onNodeWithText("Push Day").assertDoesNotExist()
        composeRule.onAllNodesWithText("62.5").assertCountEquals(8)
        composeRule.onAllNodesWithText("60").assertCountEquals(2)
        val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
        composeRule.onAllNodesWithText(dateFormatter.format(pushDay.completedAt)).assertCountEquals(8)
        composeRule.onAllNodesWithText(dateFormatter.format(chestDay.completedAt)).assertCountEquals(2)

        composeRule.onNodeWithText(context.getString(R.string.exercise_history_tab_history)).performClick()

        composeRule.onNodeWithText("Push Day").assertIsDisplayed()
    }

    @Test
    fun withoutCompletedSetsItSaysSo() {
        setContent(emptyList())

        composeRule.onNodeWithText("Bench Press").assertIsDisplayed()
        composeRule.onNodeWithText(emptyText).assertIsDisplayed()
    }

    @Test
    fun nothingIsSaidUntilTheWorkoutsHaveBeenRead() {
        setContent(null)

        composeRule.onNodeWithText(emptyText).assertDoesNotExist()
    }

    @Test
    fun theBackButtonGoesBack() {
        setContent(listOf(pushDay))

        composeRule.onNodeWithContentDescription(context.getString(R.string.exercise_history_back)).performClick()

        assertEquals(1, backs)
    }
}
