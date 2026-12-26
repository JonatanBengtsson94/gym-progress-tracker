package com.jonatanbengtsson.gymprogresstracker.ui.friends

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FakeFriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.FriendFetchResult
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FriendProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val friendsRepository = FakeFriendsRepository()
    private val viewModel by lazy { FriendProfileViewModel(2, friendsRepository) }

    private val measurement = Measurement(testId(30), Instant.parse("2026-10-04T12:00:00Z"), mapOf(MeasurementType.Weight to 82_500))
    private val workouts = listOf(
        CompletedWorkout(
            id = testId(20),
            templateId = testId(10),
            name = "Push Day",
            startedAt = Instant.parse("2026-10-04T11:00:00Z"),
            completedAt = Instant.parse("2026-10-04T12:00:00Z"),
            exercises = emptyList()
        )
    )
    private val day = LocalDate.ofInstant(measurement.measuredAt, ZoneId.systemDefault())

    @Test
    fun `fetches what the friend has logged`() {
        assertEquals(FriendProfileUiState(isLoading = true), viewModel.uiState)

        friendsRepository.workouts.value = workouts
        friendsRepository.workoutsResult.complete(FriendFetchResult.Success)
        assertTrue(viewModel.uiState.isLoading)
        friendsRepository.measurements.value = listOf(measurement)
        friendsRepository.measurementsResult.complete(FriendFetchResult.Success)

        val expected = FriendProfileUiState(workoutsByDay = mapOf(day to workouts), measurementsByDay = mapOf(day to listOf(measurement)))
        assertEquals(expected, viewModel.uiState)
        assertEquals(listOf("workouts 2", "measurements 2"), friendsRepository.calls)
    }

    @Test
    fun `shows what was fetched last time while fetching it again`() {
        friendsRepository.workouts.value = workouts
        friendsRepository.measurements.value = emptyList()

        val expected = FriendProfileUiState(workoutsByDay = mapOf(day to workouts), measurementsByDay = emptyMap(), isLoading = true)
        assertEquals(expected, viewModel.uiState)
    }

    @Test
    fun `a failure shows why until the next try`() {
        friendsRepository.measurementsResult.complete(FriendFetchResult.Success)
        for ((result, message) in listOf(
            FriendFetchResult.NotFriends to R.string.friend_error_not_friends,
            FriendFetchResult.NotLoggedIn to R.string.friend_error_not_logged_in,
            FriendFetchResult.NetworkError to R.string.friends_error_network,
            FriendFetchResult.ServerError to R.string.friends_error_server
        )) {
            friendsRepository.workoutsResult = CompletableDeferred(result)
            viewModel.load()
            assertEquals(message, viewModel.uiState.errorMessage)
        }

        friendsRepository.workoutsResult = CompletableDeferred()
        viewModel.load()
        assertNull(viewModel.uiState.errorMessage)
        assertTrue(viewModel.uiState.isLoading)
    }

    @Test
    fun `failing to fetch only the measurements shows why`() {
        friendsRepository.workoutsResult.complete(FriendFetchResult.Success)
        friendsRepository.measurementsResult.complete(FriendFetchResult.NetworkError)

        assertEquals(R.string.friends_error_network, viewModel.uiState.errorMessage)
        assertFalse(viewModel.uiState.isLoading)
    }

    @Test
    fun `removing the friend ends the profile`() {
        viewModel.removeFriend()
        viewModel.removeFriend()
        assertTrue(viewModel.uiState.isRemoving)

        friendsRepository.updateResult.complete(RefreshResult.Success)

        assertTrue(viewModel.uiState.isRemoved)
        assertEquals(listOf("workouts 2", "measurements 2", "remove 2"), friendsRepository.calls)
    }

    @Test
    fun `a friend that couldn't be removed can be tried again`() {
        viewModel.removeFriend()
        friendsRepository.updateResult.complete(RefreshResult.NetworkError)

        assertEquals(R.string.friends_error_network, viewModel.uiState.errorMessage)
        assertFalse(viewModel.uiState.isRemoved)
        assertFalse(viewModel.uiState.isRemoving)
    }
}
