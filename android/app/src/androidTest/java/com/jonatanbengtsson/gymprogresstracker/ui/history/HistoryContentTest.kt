package com.jonatanbengtsson.gymprogresstracker.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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
        exercises = emptyList()
    )

    private val emptyText = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.history_empty)

    private fun setContent(uiState: HistoryUiState) {
        composeRule.setContent {
            GymProgressTrackerTheme { HistoryContent(uiState = uiState) }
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
