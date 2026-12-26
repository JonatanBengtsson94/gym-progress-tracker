package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FeedEntry
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class FeedContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bob = Friend(2, "bob", "Bob", "Brown")
    private val carol = Friend(3, "carol", "Carol", "Clark")

    private var uiState by mutableStateOf(FeedUiState(isLoggedIn = true))
    private val calls = mutableListOf<String>()

    private fun setContent(uiState: FeedUiState) {
        this.uiState = uiState
        composeRule.setContent {
            GymProgressTrackerTheme {
                FeedContent(
                    uiState = this.uiState,
                    onRefresh = { calls += "refresh" },
                    onLoadMore = { calls += "more" },
                    onWorkoutClick = { friendId, workoutId -> calls += "open $workoutId of $friendId" }
                )
            }
        }
    }

    private fun str(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun workout(id: Int, name: String) = FeedEntry.Workout(
        bob,
        CompletedWorkout(
            id = testId(id),
            templateId = testId(10),
            name = name,
            startedAt = Instant.parse("2026-10-04T17:00:00Z"),
            completedAt = Instant.parse("2026-10-04T18:00:00Z"),
            exercises = emptyList()
        )
    )

    private val measured = FeedEntry.Measured(
        carol,
        // The id of a workout too, as nothing keeps the two apart.
        Measurement(testId(1), Instant.parse("2026-10-04T07:00:00Z"), mapOf(MeasurementType.Weight to 62_500, MeasurementType.Waist to 700))
    )

    @Test
    fun entriesShowWhoLoggedThemAndWhat() {
        setContent(FeedUiState(isLoggedIn = true, entries = listOf(workout(1, "Push Day"), measured)))

        for (text in listOf("Bob Brown", "Push Day", "Carol Clark", "2 measurements")) {
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        composeRule.onNodeWithText(str(R.string.feed_empty)).assertDoesNotExist()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aWorkoutCanBeOpened() {
        setContent(FeedUiState(isLoggedIn = true, entries = listOf(workout(1, "Push Day"), measured)))

        composeRule.onNodeWithText("Push Day").performClick()

        assertEquals(listOf("open ${testId(1)} of 2"), calls)
    }

    @Test
    fun expandingAMeasurementListsItsValues() {
        setContent(FeedUiState(isLoggedIn = true, entries = listOf(measured)))
        composeRule.onNodeWithText("62.5 kg").assertDoesNotExist()

        composeRule.onNodeWithText("2 measurements").performClick()

        composeRule.onNodeWithText("62.5 kg").assertIsDisplayed()
        composeRule.onNodeWithText("70 cm").assertIsDisplayed()
    }

    @Test
    fun scrollingToTheEndLoadsMoreOncePerPage() {
        val entries = List(30) { workout(it, "Workout $it") }
        setContent(FeedUiState(isLoggedIn = true, entries = entries, moreUntil = Instant.parse("2026-10-04T07:00:00Z")))
        composeRule.waitForIdle()
        assertEquals(emptyList<String>(), calls)

        // The spinner after the entries never lets the test go idle.
        composeRule.mainClock.autoAdvance = false
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        composeRule.mainClock.advanceTimeBy(1000)
        assertEquals(listOf("more"), calls)

        uiState = uiState.copy(moreUntil = Instant.parse("2026-10-03T07:00:00Z"))
        composeRule.mainClock.advanceTimeBy(1000)
        assertEquals(listOf("more", "more"), calls)
    }

    @Test
    fun aFailureToLoadMoreCanBeRetried() {
        setContent(
            FeedUiState(isLoggedIn = true, entries = listOf(measured), moreUntil = Instant.parse("2026-10-04T07:00:00Z"), moreErrorMessage = R.string.friends_error_network)
        )
        composeRule.onNodeWithText(str(R.string.friends_error_network)).assertIsDisplayed()
        composeRule.runOnIdle { calls.clear() }

        composeRule.onNodeWithText(str(R.string.friend_retry)).performClick()

        assertEquals(listOf("more"), calls)
    }

    @Test
    fun pullingDownRefreshes() {
        setContent(FeedUiState(isLoggedIn = true, entries = listOf(measured)))

        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }

        composeRule.runOnIdle { assertEquals(listOf("refresh"), calls) }
    }

    @Test
    fun whatARefreshBroughtIsScrolledTo() {
        val entries = List(30) { workout(it, "Workout $it") }
        setContent(FeedUiState(isLoggedIn = true, entries = entries))

        composeRule.runOnIdle { uiState = uiState.copy(isRefreshing = true) }
        composeRule.runOnIdle { uiState = uiState.copy(isRefreshing = false, entries = listOf(workout(30, "New workout")) + entries) }
        // A bit of an entry scrolled past still shows in the padding above the first one.
        assertTrue(composeRule.onNodeWithText("New workout").getUnclippedBoundsInRoot().top > 0.dp)

        composeRule.runOnIdle { uiState = uiState.copy(isRefreshing = true) }
        composeRule.runOnIdle { uiState = uiState.copy(isRefreshing = false, errorMessage = R.string.friends_error_network) }
        composeRule.onNodeWithText(str(R.string.friends_error_network)).assertIsDisplayed()
    }

    @Test
    fun theScrollPositionIsKeptWhenComingBack() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            GymProgressTrackerTheme {
                FeedContent(
                    uiState = FeedUiState(isLoggedIn = true, entries = List(30) { workout(it, "Workout $it") }),
                    onRefresh = {},
                    onLoadMore = {},
                    onWorkoutClick = { _, _ -> }
                )
            }
        }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("Workout 20").assertIsDisplayed()
    }

    @Test
    fun aFailureIsShownAboveTheEntriesAndCanBeRetried() {
        setContent(FeedUiState(isLoggedIn = true, entries = listOf(measured), errorMessage = R.string.friends_error_network))
        composeRule.onNodeWithText(str(R.string.friends_error_network)).assertIsDisplayed()
        composeRule.onNodeWithText("Carol Clark").assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.friend_retry)).performClick()

        assertEquals(listOf("refresh"), calls)
    }

    @Test
    fun withoutEntriesItSaysSo() {
        setContent(FeedUiState(isLoggedIn = true, entries = emptyList()))

        composeRule.onNodeWithText(str(R.string.feed_empty)).assertIsDisplayed()
    }

    @Test
    fun loggedOutItAsksToLogIn() {
        setContent(FeedUiState(isLoggedIn = false))

        composeRule.onNodeWithText(str(R.string.feed_not_logged_in)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.feed_empty)).assertCountEquals(0)
    }
}
