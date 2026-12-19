package com.jonatanbengtsson.gymprogresstracker.ui.friends

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.FakeFriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.FakeSessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.FriendRequestResult
import com.jonatanbengtsson.gymprogresstracker.data.Friends
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FriendsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sessionRepository = FakeSessionRepository(SessionState.LoggedIn("session-123", "alice"))
    private val friendsRepository = FakeFriendsRepository()
    private val bob = Friend(2, "bob", "Bob", "Brown")

    // Created lazily so each test can set up the fakes first.
    private val viewModel by lazy { FriendsViewModel(sessionRepository, friendsRepository) }

    /** Completes the fetch under way, leaving the next one or change to wait. */
    private fun finishUpdate(result: RefreshResult = RefreshResult.Success) {
        val update = friendsRepository.updateResult
        friendsRepository.updateResult = CompletableDeferred()
        update.complete(result)
    }

    @Test
    fun `fetches the friends at the start`() {
        assertEquals(FriendsUiState(isLoggedIn = true, isUpdating = true), viewModel.uiState)

        friendsRepository.friends.value = Friends(friends = listOf(bob))
        finishUpdate()

        assertEquals(FriendsUiState(isLoggedIn = true, friends = Friends(friends = listOf(bob))), viewModel.uiState)
        assertEquals(listOf("refresh"), friendsRepository.calls)
    }

    @Test
    fun `fetches nothing until the user has logged in`() {
        sessionRepository.session.value = SessionState.LoggedOut("alice")
        viewModel.refresh()
        assertEquals(FriendsUiState(), viewModel.uiState)
        assertEquals(emptyList<String>(), friendsRepository.calls)

        sessionRepository.session.value = SessionState.LoggedIn("session-123", "alice")

        assertTrue(viewModel.uiState.isLoggedIn)
        assertEquals(listOf("refresh"), friendsRepository.calls)
    }

    @Test
    fun `a failure shows why until the next try`() {
        viewModel
        finishUpdate(RefreshResult.NetworkError)
        assertEquals(R.string.friends_error_network, viewModel.uiState.errorMessage)

        viewModel.refresh()
        assertNull(viewModel.uiState.errorMessage)

        finishUpdate(RefreshResult.ServerError)
        assertEquals(R.string.friends_error_server, viewModel.uiState.errorMessage)
    }

    @Test
    fun `requests are accepted and removed one at a time`() {
        viewModel
        finishUpdate()

        viewModel.acceptRequest(bob)
        assertTrue(viewModel.uiState.isUpdating)
        viewModel.removeRequest(bob)
        finishUpdate()
        assertFalse(viewModel.uiState.isUpdating)
        viewModel.removeRequest(bob)

        assertEquals(listOf("refresh", "accept 2", "remove 2"), friendsRepository.calls)
    }

    @Test
    fun `the add friend dialog closes once the request is sent`() {
        viewModel.openAddFriend()
        assertEquals(AddFriendUiState(), viewModel.uiState.addFriend)

        viewModel.sendRequest("bob")
        viewModel.sendRequest("bob")
        assertEquals(AddFriendUiState(isSending = true), viewModel.uiState.addFriend)

        friendsRepository.requestResult.complete(FriendRequestResult.Success)
        assertNull(viewModel.uiState.addFriend)
        assertEquals(listOf("refresh", "request bob"), friendsRepository.calls)
    }

    @Test
    fun `the add friend dialog stays open with why the request couldn't be sent`() {
        viewModel.openAddFriend()

        for ((result, message) in listOf(
            FriendRequestResult.UnknownUser to R.string.add_friend_error_unknown_user,
            FriendRequestResult.OwnUsername to R.string.add_friend_error_own_username,
            FriendRequestResult.NetworkError to R.string.friends_error_network,
            FriendRequestResult.ServerError to R.string.friends_error_server
        )) {
            friendsRepository.requestResult = CompletableDeferred(result)
            viewModel.sendRequest("bob")
            assertEquals(AddFriendUiState(errorMessage = message), viewModel.uiState.addFriend)
        }
    }

    @Test
    fun `the add friend dialog stays closed if it was closed before the request failed`() {
        viewModel.openAddFriend()
        viewModel.sendRequest("bob")
        viewModel.closeAddFriend()

        friendsRepository.requestResult.complete(FriendRequestResult.UnknownUser)

        assertNull(viewModel.uiState.addFriend)
    }
}
