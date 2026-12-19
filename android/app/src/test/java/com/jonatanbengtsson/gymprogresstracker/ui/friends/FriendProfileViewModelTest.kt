package com.jonatanbengtsson.gymprogresstracker.ui.friends

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.CompletedWorkout
import com.jonatanbengtsson.gymprogresstracker.data.FakeFriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.FriendWorkoutsResult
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

class FriendProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val friendsRepository = FakeFriendsRepository()
    private val viewModel by lazy { FriendProfileViewModel(2, friendsRepository) }

    private val workouts = listOf(
        CompletedWorkout(
            id = testId(20),
            templateId = testId(10),
            name = "Push Day",
            startedAt = Instant.parse("2026-10-04T17:00:00Z"),
            completedAt = Instant.parse("2026-10-04T18:00:00Z"),
            exercises = emptyList()
        )
    )

    @Test
    fun `fetches the friend's workouts`() {
        assertEquals(FriendProfileUiState(isLoading = true), viewModel.uiState)

        friendsRepository.workouts.value = workouts
        friendsRepository.workoutsResult.complete(FriendWorkoutsResult.Success)

        assertEquals(FriendProfileUiState(workouts = workouts), viewModel.uiState)
        assertEquals(listOf("workouts 2"), friendsRepository.calls)
    }

    @Test
    fun `shows the workouts from last time while fetching them again`() {
        friendsRepository.workouts.value = workouts

        assertEquals(FriendProfileUiState(workouts = workouts, isLoading = true), viewModel.uiState)
    }

    @Test
    fun `a failure shows why until the next try`() {
        for ((result, message) in listOf(
            FriendWorkoutsResult.NotFriends to R.string.friend_error_not_friends,
            FriendWorkoutsResult.NotLoggedIn to R.string.friend_error_not_logged_in,
            FriendWorkoutsResult.NetworkError to R.string.friends_error_network,
            FriendWorkoutsResult.ServerError to R.string.friends_error_server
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
    fun `removing the friend ends the profile`() {
        viewModel.removeFriend()
        viewModel.removeFriend()
        assertTrue(viewModel.uiState.isRemoving)

        friendsRepository.updateResult.complete(RefreshResult.Success)

        assertTrue(viewModel.uiState.isRemoved)
        assertEquals(listOf("workouts 2", "remove 2"), friendsRepository.calls)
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
