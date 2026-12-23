package com.jonatanbengtsson.gymprogresstracker.ui.user

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.AutoSyncState
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FakeSessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import com.jonatanbengtsson.gymprogresstracker.data.SyncResult
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.uuid.Uuid

class UserViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sessionRepository = FakeSessionRepository(SessionState.LoggedIn("session-123", "alice"))
    private val completedWorkouts = MutableStateFlow(emptyList<CompletedWorkout>())
    private val measurements = MutableStateFlow(emptyList<Measurement>())
    private val pendingChanges = MutableStateFlow(0)
    private val syncState = MutableStateFlow(AutoSyncState())

    // Created lazily so each test can set up the fakes first.
    private val viewModel by lazy { UserViewModel(sessionRepository, completedWorkouts, measurements, pendingChanges, syncState) }

    @Test
    fun `shows who is logged in`() {
        assertEquals(UserUiState(username = "alice", isLoggedIn = true), viewModel.uiState)
    }

    @Test
    fun `shows who the device belongs to while logged out`() {
        sessionRepository.session.value = SessionState.LoggedOut("alice")

        assertEquals(UserUiState(username = "alice"), viewModel.uiState)
    }

    @Test
    fun `shows nobody before anyone has logged in`() {
        sessionRepository.session.value = SessionState.LoggedOut(null)

        assertEquals(UserUiState(), viewModel.uiState)
    }

    @Test
    fun `shows when the session ends`() {
        viewModel

        sessionRepository.session.value = SessionState.LoggedOut("alice")

        assertEquals(UserUiState(username = "alice"), viewModel.uiState)
    }

    @Test
    fun `shows how many changes are waiting to sync`() {
        viewModel

        pendingChanges.value = 2

        assertEquals(2, viewModel.uiState.pendingChanges)
    }

    @Test
    fun `groups workouts by the day they were completed on in the device's time zone`() {
        val earlyMorning = workoutCompletedAt(LocalDateTime.of(2026, 10, 9, 0, 10))
        val lateEvening = workoutCompletedAt(LocalDateTime.of(2026, 10, 5, 23, 50))
        val sameAfternoon = workoutCompletedAt(LocalDateTime.of(2026, 10, 5, 16, 0))
        viewModel

        completedWorkouts.value = listOf(earlyMorning, lateEvening, sameAfternoon)

        assertEquals(
            mapOf(
                LocalDate.of(2026, 10, 9) to listOf(earlyMorning),
                LocalDate.of(2026, 10, 5) to listOf(lateEvening, sameAfternoon)
            ),
            viewModel.uiState.workoutsByDay
        )
    }

    @Test
    fun `groups measurements by the day they were taken in the device's time zone`() {
        fun measuredAt(localTime: LocalDateTime) =
            Measurement(Uuid.random(), localTime.atZone(ZoneId.systemDefault()).toInstant(), mapOf(MeasurementType.Weight to 82500))
        val earlyMorning = measuredAt(LocalDateTime.of(2026, 10, 9, 0, 10))
        val lateEvening = measuredAt(LocalDateTime.of(2026, 10, 5, 23, 50))
        val sameMorning = measuredAt(LocalDateTime.of(2026, 10, 5, 7, 0))
        viewModel

        measurements.value = listOf(earlyMorning, lateEvening, sameMorning)

        assertEquals(
            mapOf(
                LocalDate.of(2026, 10, 9) to listOf(earlyMorning),
                LocalDate.of(2026, 10, 5) to listOf(lateEvening, sameMorning)
            ),
            viewModel.uiState.measurementsByDay
        )
    }

    @Test
    fun `shows a sync in progress`() {
        viewModel

        syncState.value = AutoSyncState(isSyncing = true)

        assertTrue(viewModel.uiState.isSyncing)
    }

    @Test
    fun `network error syncing shows network error`() {
        assertSyncErrorFor(SyncResult.NetworkError, R.string.user_sync_error_network)
    }

    @Test
    fun `server error syncing shows server error`() {
        assertSyncErrorFor(SyncResult.ServerError, R.string.user_sync_error_server)
    }

    @Test
    fun `a sync without a session or a successful one shows no error`() {
        for (result in listOf(SyncResult.NotLoggedIn, SyncResult.Success)) {
            syncState.value = AutoSyncState(lastResult = SyncResult.NetworkError)
            viewModel

            syncState.value = AutoSyncState(lastResult = result)

            assertNull(viewModel.uiState.syncErrorMessage)
        }
    }

    private fun workoutCompletedAt(localTime: LocalDateTime): CompletedWorkout {
        val completedAt = localTime.atZone(ZoneId.systemDefault()).toInstant()
        return CompletedWorkout(Uuid.random(), Uuid.random(), "Push Day", completedAt.minusSeconds(3600), completedAt, emptyList())
    }

    private fun assertSyncErrorFor(result: SyncResult, expectedMessage: Int) {
        viewModel

        syncState.value = AutoSyncState(lastResult = result)

        assertEquals(expectedMessage, viewModel.uiState.syncErrorMessage)
    }
}
