package com.jonatanbengtsson.liftnotes.ui.user

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.CompletedWorkout
import com.jonatanbengtsson.liftnotes.data.Measurement
import com.jonatanbengtsson.liftnotes.data.MeasurementType
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme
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
class UserContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var logInClicks = 0
    private val openedWorkouts = mutableListOf<Uuid>()
    private val openedMeasurements = mutableListOf<Uuid>()

    private fun setContent(uiState: UserUiState) {
        composeRule.setContent {
            LiftnotesTheme {
                UserContent(
                    uiState = uiState,
                    today = LocalDate.of(2026, 10, 16),
                    onLogIn = { logInClicks++ },
                    onWorkoutClick = { openedWorkouts += it },
                    onMeasurementClick = { openedMeasurements += it }
                )
            }
        }
    }

    private fun str(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun total(@PluralsRes id: Int, count: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.resources.getQuantityString(id, count)

    private fun waitingToSync(count: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.resources.getQuantityString(R.plurals.user_pending, count, count)

    @Test
    fun showsWhoIsLoggedIn() {
        setContent(UserUiState(username = "alice", isLoggedIn = true))

        composeRule.onNodeWithText(str(R.string.user_logged_in_as)).assertIsDisplayed()
        composeRule.onNodeWithText("alice").assertIsDisplayed()
    }

    @Test
    fun beforeAnyoneHasLoggedInSaysSo() {
        setContent(UserUiState())

        composeRule.onNodeWithText(str(R.string.user_not_logged_in)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.user_logged_out)).assertDoesNotExist()
    }

    @Test
    fun beforeAnyoneHasLoggedInNothingClaimsToBeSynced() {
        setContent(UserUiState())

        composeRule.onNodeWithText(str(R.string.user_all_synced)).assertDoesNotExist()
    }

    @Test
    fun beforeAnyoneHasLoggedInWaitingChangesStillShow() {
        setContent(UserUiState(pendingChanges = 2))

        composeRule.onNodeWithText(waitingToSync(2)).assertIsDisplayed()
    }

    @Test
    fun beforeAnyoneHasLoggedInTheButtonLogsIn() {
        setContent(UserUiState())

        composeRule.onNodeWithText(str(R.string.user_log_in_to_sync)).performClick()

        assertEquals(1, logInClicks)
    }

    @Test
    fun loggedOutTheButtonLogsIn() {
        setContent(UserUiState(username = "alice"))

        composeRule.onNodeWithText(str(R.string.user_log_in_to_sync)).performClick()

        assertEquals(1, logInClicks)
    }

    @Test
    fun loggedInThereIsNoButton() {
        setContent(UserUiState(username = "alice", isLoggedIn = true))

        composeRule.onNodeWithText(str(R.string.user_log_in_to_sync)).assertDoesNotExist()
    }

    @Test
    fun showsWhoTheDeviceBelongsToWhileLoggedOut() {
        setContent(UserUiState(username = "alice"))

        composeRule.onNodeWithText(str(R.string.user_logged_out)).assertIsDisplayed()
        composeRule.onNodeWithText("alice").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.user_logged_in_as)).assertDoesNotExist()
    }

    @Test
    fun changesWaitingToSyncShowHowMany() {
        setContent(UserUiState(username = "alice", isLoggedIn = true, pendingChanges = 2))

        composeRule.onNodeWithText(waitingToSync(2)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.user_all_synced)).assertDoesNotExist()
    }

    @Test
    fun nothingWaitingSaysEverythingIsSynced() {
        setContent(UserUiState(username = "alice", isLoggedIn = true))

        composeRule.onNodeWithText(str(R.string.user_all_synced)).assertIsDisplayed()
    }

    @Test
    fun syncingShowsProgress() {
        setContent(UserUiState(username = "alice", isLoggedIn = true, pendingChanges = 1, isSyncing = true))

        composeRule.onNodeWithText(str(R.string.user_syncing)).assertIsDisplayed()
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        composeRule.onNodeWithText(waitingToSync(1)).assertDoesNotExist()
    }

    @Test
    fun aFailedSyncShowsWhy() {
        setContent(UserUiState(username = "alice", isLoggedIn = true, pendingChanges = 1, syncErrorMessage = R.string.user_sync_error_network))

        composeRule.onNodeWithText(str(R.string.user_sync_error_network)).assertIsDisplayed()
    }

    @Test
    fun loggedOutAnEarlierFailedSyncIsntShown() {
        setContent(UserUiState(username = "alice", pendingChanges = 1, syncErrorMessage = R.string.user_sync_error_network))

        composeRule.onNodeWithText(str(R.string.user_sync_error_network)).assertDoesNotExist()
        composeRule.onNodeWithText(waitingToSync(1)).assertIsDisplayed()
    }

    private fun describe(day: LocalDate, @StringRes vararg labels: Int) =
        (listOf(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(day)) + labels.map { str(it) }).joinToString()

    @Test
    fun theCalendarTellsDaysWithAWorkoutFromDaysWithout() {
        setContent(UserUiState(username = "alice", workoutsByDay = mapOf(LocalDate.of(2026, 10, 5) to emptyList())))

        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 4))).assertExists()
        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 5), R.string.calendar_workout)).assertExists()
        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 6), R.string.calendar_no_workout)).assertExists()
        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 16), R.string.calendar_today)).assertExists()
    }

    @Test
    fun theCalendarGoesBackToTheMonthOfTheFirstWorkout() {
        setContent(UserUiState(username = "alice", workoutsByDay = mapOf(LocalDate.of(2026, 9, 30) to emptyList())))
        val previous = composeRule.onNodeWithContentDescription(str(R.string.calendar_previous_month))
        val next = composeRule.onNodeWithContentDescription(str(R.string.calendar_next_month))
        next.assertIsNotEnabled()

        previous.performClick()

        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 9, 30), R.string.calendar_workout)).assertExists()
        previous.assertIsNotEnabled()
        next.assertIsEnabled()
    }

    private fun workout(name: String) = CompletedWorkout(
        id = Uuid.random(),
        templateId = Uuid.random(),
        name = name,
        startedAt = Instant.parse("2026-10-05T11:00:00Z"),
        completedAt = Instant.parse("2026-10-05T12:00:00Z"),
        exercises = emptyList()
    )

    @Test
    fun tappingADayShowsItsWorkoutsUntilItsTappedAgain() {
        val day = LocalDate.of(2026, 10, 5)
        val workoutsByDay = mapOf(
            LocalDate.of(2026, 10, 7) to listOf(workout("Leg Day")),
            day to listOf(workout("Push Day"), workout("Pull Day"))
        )
        setContent(UserUiState(username = "alice", workoutsByDay = workoutsByDay))
        composeRule.onNodeWithText("Push Day").assertDoesNotExist()

        composeRule.onNodeWithContentDescription(describe(day, R.string.calendar_workout)).performScrollTo().performClick()

        composeRule.onNodeWithText("Push Day").assertExists()
        composeRule.onNodeWithText("Pull Day").assertExists()
        composeRule.onNodeWithText("Leg Day").assertDoesNotExist()

        composeRule.onNodeWithContentDescription(describe(day, R.string.calendar_workout)).performScrollTo().performClick()

        composeRule.onNodeWithText("Push Day").assertDoesNotExist()
    }

    @Test
    fun tappingADayWithoutWorkoutsSaysSoUntilItsTappedAgain() {
        setContent(UserUiState(username = "alice", workoutsByDay = mapOf(LocalDate.of(2026, 10, 5) to listOf(workout("Push Day")))))
        val day = composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 6), R.string.calendar_no_workout))

        day.performScrollTo().performClick()

        composeRule.onNodeWithText(str(R.string.calendar_day_empty)).assertExists()

        day.performScrollTo().performClick()

        composeRule.onNodeWithText(str(R.string.calendar_day_empty)).assertDoesNotExist()
    }

    @Test
    fun tappingTodayOrAFutureDayTellsThemApart() {
        setContent(UserUiState(username = "alice"))

        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 16), R.string.calendar_today)).performScrollTo().performClick()
        composeRule.onNodeWithText(str(R.string.calendar_day_today_empty)).assertExists()

        composeRule.onNodeWithContentDescription(describe(LocalDate.of(2026, 10, 17))).performScrollTo().performClick()
        composeRule.onNodeWithText(str(R.string.calendar_day_in_future)).assertExists()
        composeRule.onNodeWithText(str(R.string.calendar_day_today_empty)).assertDoesNotExist()
    }

    @Test
    fun tappingAWorkoutOfTheDayOpensIt() {
        val day = LocalDate.of(2026, 10, 5)
        val pushDay = workout("Push Day")
        setContent(UserUiState(username = "alice", workoutsByDay = mapOf(day to listOf(pushDay))))
        composeRule.onNodeWithContentDescription(describe(day, R.string.calendar_workout)).performScrollTo().performClick()

        composeRule.onNodeWithText("Push Day").performScrollTo().performClick()

        assertEquals(listOf(pushDay.id), openedWorkouts)
    }

    private fun measurement(vararg values: Pair<MeasurementType, Int>) =
        Measurement(Uuid.random(), Instant.parse("2026-10-05T06:30:00Z"), mapOf(*values))

    @Test
    fun tappingADayShowsItsWorkoutsAndMeasurements() {
        val day = LocalDate.of(2026, 10, 5)
        setContent(
            UserUiState(
                username = "alice",
                workoutsByDay = mapOf(day to listOf(workout("Push Day"))),
                measurementsByDay = mapOf(
                    day to listOf(measurement(MeasurementType.Weight to 82500, MeasurementType.Shoulders to 1205)),
                    day.plusDays(1) to listOf(measurement(MeasurementType.Waist to 850))
                )
            )
        )

        composeRule.onNodeWithContentDescription(describe(day, R.string.calendar_workout, R.string.calendar_measurements))
            .performScrollTo().performClick()

        composeRule.onNodeWithText("Push Day").assertExists()
        composeRule.onNodeWithText("Waist 85 cm").assertDoesNotExist()
        composeRule.onNodeWithText("2 measurements").performScrollTo().performClick()
        composeRule.onNodeWithText("82.5 kg").assertExists()
        composeRule.onNodeWithText("120.5 cm").assertExists()
        assertEquals(emptyList<Uuid>(), openedMeasurements)
    }

    @Test
    fun aMeasurementOfTheSelectedDayOpensWhenTapped() {
        val day = LocalDate.of(2026, 10, 5)
        val weight = measurement(MeasurementType.Weight to 82500)
        setContent(UserUiState(username = "alice", measurementsByDay = mapOf(day to listOf(weight))))
        composeRule.onNodeWithContentDescription(describe(day, R.string.calendar_measurements)).performScrollTo().performClick()

        composeRule.onNodeWithText("Weight 82.5 kg").performScrollTo().performClick()

        assertEquals(listOf(weight.id), openedMeasurements)
    }

    @Test
    fun theTotalsCountEveryWorkoutAndEveryThingMeasured() {
        setContent(
            UserUiState(
                username = "alice",
                workoutsByDay = mapOf(
                    LocalDate.of(2026, 10, 5) to listOf(workout("Push Day"), workout("Leg Day")),
                    LocalDate.of(2026, 9, 30) to listOf(workout("Push Day"))
                ),
                measurementsByDay = mapOf(
                    LocalDate.of(2026, 10, 5) to listOf(measurement(MeasurementType.Weight to 82500, MeasurementType.Waist to 850)),
                    LocalDate.of(2026, 9, 30) to listOf(measurement(MeasurementType.Weight to 83000))
                )
            )
        )

        composeRule.onNodeWithText(total(R.plurals.total_workouts, 3)).assertTextEquals("3", total(R.plurals.total_workouts, 3))
        composeRule.onNodeWithText(total(R.plurals.total_measurements, 3)).assertTextEquals("3", total(R.plurals.total_measurements, 3))
    }

    @Test
    fun theCalendarGoesBackToTheMonthOfTheFirstMeasurements() {
        val day = LocalDate.of(2026, 9, 30)
        setContent(UserUiState(username = "alice", measurementsByDay = mapOf(day to listOf(measurement(MeasurementType.Weight to 82500)))))

        composeRule.onNodeWithContentDescription(str(R.string.calendar_previous_month)).performClick()

        composeRule.onNodeWithContentDescription(describe(day, R.string.calendar_measurements)).assertExists()
    }
}
