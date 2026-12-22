package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class FriendProfileContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val pushDay = workout(20, "Push Day", "2026-10-07T12:00:00Z")
    private val legDay = workout(21, "Leg Day", "2026-10-05T12:00:00Z")

    private var removals = 0
    private var retries = 0
    private val openedWorkouts = mutableListOf<Uuid>()

    private fun workout(n: Int, name: String, completedAt: String) = CompletedWorkout(
        id = testId(n),
        templateId = testId(10),
        name = name,
        startedAt = Instant.parse(completedAt).minusSeconds(3600),
        completedAt = Instant.parse(completedAt),
        exercises = emptyList()
    )

    private fun setContent(uiState: FriendProfileUiState) {
        composeRule.setContent {
            GymProgressTrackerTheme {
                FriendProfileContent(
                    friend = Friend(2, "bob", "Bob", "Brown"),
                    uiState = uiState,
                    today = LocalDate.of(2026, 10, 16),
                    onBack = {},
                    onRetry = { retries++ },
                    onRemove = { removals++ },
                    onWorkoutClick = { openedWorkouts += it }
                )
            }
        }
    }

    private fun str(@StringRes id: Int, vararg args: Any) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun scrollTo(text: String) = composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    @Test
    fun theFriendsWorkoutsAreShownAndCanBeOpened() {
        setContent(FriendProfileUiState(workouts = listOf(pushDay, legDay)))

        composeRule.onNodeWithText("Bob Brown").assertIsDisplayed()
        composeRule.onNodeWithText("bob").assertIsDisplayed()
        scrollTo("Push Day")
        scrollTo("Leg Day")
        composeRule.onNodeWithText("Leg Day").performClick()

        assertEquals(listOf(legDay.id), openedWorkouts)
    }

    @Test
    fun tappingADayShowsOnlyItsWorkouts() {
        setContent(FriendProfileUiState(workouts = listOf(pushDay, legDay)))
        val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(LocalDate.of(2026, 10, 5))

        composeRule.onNodeWithContentDescription("$day, ${str(R.string.calendar_workout)}").performClick()

        scrollTo("Leg Day")
        composeRule.onNodeWithText("Push Day").assertDoesNotExist()
    }

    @Test
    fun tappingADayWithoutWorkoutsSaysSoInsteadOfListingThem() {
        setContent(FriendProfileUiState(workouts = listOf(pushDay, legDay)))
        val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(LocalDate.of(2026, 10, 6))

        composeRule.onNodeWithContentDescription("$day, ${str(R.string.calendar_no_workout)}").performClick()

        scrollTo(str(R.string.calendar_day_empty))
        composeRule.onNodeWithText("Push Day").assertDoesNotExist()
        composeRule.onNodeWithText("Leg Day").assertDoesNotExist()
    }

    @Test
    fun aFriendWithoutWorkoutsSaysSo() {
        setContent(FriendProfileUiState(workouts = emptyList()))

        scrollTo(str(R.string.friend_no_workouts))
    }

    @Test
    fun aFailureIsShownAndCanBeTriedAgain() {
        setContent(FriendProfileUiState(errorMessage = R.string.friends_error_network))

        composeRule.onNodeWithText(str(R.string.friends_error_network)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.friend_retry)).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun removingTheFriendNeedsToBeConfirmed() {
        setContent(FriendProfileUiState(workouts = emptyList()))

        composeRule.onNodeWithText(str(R.string.friend_remove)).performClick()
        composeRule.onNodeWithText(str(R.string.friend_remove_cancel)).performClick()
        assertEquals(0, removals)

        composeRule.onNodeWithText(str(R.string.friend_remove)).performClick()
        composeRule.onNodeWithText(str(R.string.friend_remove_title, "Bob Brown")).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.friend_remove_confirm)).performClick()
        assertEquals(1, removals)
    }
}
