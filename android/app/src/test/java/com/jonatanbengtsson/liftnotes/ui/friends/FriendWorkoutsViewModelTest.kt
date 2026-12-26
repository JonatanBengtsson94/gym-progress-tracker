package com.jonatanbengtsson.liftnotes.ui.friends

import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.FakeFriendsRepository
import com.jonatanbengtsson.liftnotes.data.FriendFetchResult
import com.jonatanbengtsson.liftnotes.ui.login.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FriendWorkoutsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val friendsRepository = FakeFriendsRepository()
    private val viewModel by lazy { FriendWorkoutsViewModel(2, friendsRepository) }

    @Test
    fun `workouts in memory aren't fetched again`() {
        friendsRepository.workouts.value = emptyList()

        assertEquals(FriendWorkoutsUiState(isLoaded = true), viewModel.uiState)
        assertEquals(emptyList<String>(), friendsRepository.calls)
    }

    @Test
    fun `missing workouts are fetched`() {
        assertEquals(FriendWorkoutsUiState(), viewModel.uiState)
        assertEquals(listOf("workouts 2"), friendsRepository.calls)

        friendsRepository.workouts.value = emptyList()
        friendsRepository.workoutsResult.complete(FriendFetchResult.Success)

        assertEquals(FriendWorkoutsUiState(isLoaded = true), viewModel.uiState)
    }

    @Test
    fun `a failure shows why until the next try`() {
        friendsRepository.workoutsResult.complete(FriendFetchResult.NetworkError)
        assertEquals(FriendWorkoutsUiState(errorMessage = R.string.friends_error_network), viewModel.uiState)

        friendsRepository.workoutsResult = CompletableDeferred()
        viewModel.load()

        assertEquals(FriendWorkoutsUiState(), viewModel.uiState)
    }
}
