package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiFriendsRepositoryTest {

    private val bob = Friend(2, "bob", "Bob", "Brown")
    private val carol = Friend(3, "carol", "Carol", "Clark")

    /** Answers with the results set by the test, recording every call but getFriends. */
    private class FakeFriendsApi : FriendsApi {
        var friends: ApiResult<Friends> = ApiResult.Success(Friends())
        var changed: ApiResult<Unit> = ApiResult.Success(Unit)
        val changes = mutableListOf<String>()

        override suspend fun getFriends() = friends
        override suspend fun sendRequest(username: String) = changed.also { changes += "request $username" }
        override suspend fun acceptRequest(userId: Int) = changed.also { changes += "accept $userId" }
        override suspend fun removeFriend(userId: Int) = changed.also { changes += "remove $userId" }
    }

    private val api = FakeFriendsApi()
    private val repository = ApiFriendsRepository(api)

    @Test
    fun `there are no friends until they have been fetched`() = runTest {
        api.friends = ApiResult.Success(Friends(friends = listOf(bob)))
        assertNull(repository.friends.value)

        assertEquals(RefreshResult.Success, repository.refresh())

        assertEquals(Friends(friends = listOf(bob)), repository.friends.value)
    }

    @Test
    fun `a failed refresh keeps the friends`() = runTest {
        api.friends = ApiResult.Success(Friends(friends = listOf(bob)))
        repository.refresh()

        for ((failure, expected) in listOf(
            ApiResult.NetworkError to RefreshResult.NetworkError,
            ApiResult.Unauthorized to RefreshResult.NotLoggedIn,
            ApiResult.ServerError to RefreshResult.ServerError,
            ApiResult.Rejected(404) to RefreshResult.ServerError
        )) {
            api.friends = failure
            assertEquals(expected, repository.refresh())
            assertEquals(Friends(friends = listOf(bob)), repository.friends.value)
        }
    }

    @Test
    fun `changes are sent and show in the friends`() = runTest {
        api.friends = ApiResult.Success(Friends(sentRequests = listOf(bob)))
        assertEquals(FriendRequestResult.Success, repository.sendRequest("bob"))
        assertEquals(Friends(sentRequests = listOf(bob)), repository.friends.value)

        api.friends = ApiResult.Success(Friends(friends = listOf(carol)))
        assertEquals(RefreshResult.Success, repository.acceptRequest(3))
        assertEquals(Friends(friends = listOf(carol)), repository.friends.value)

        api.friends = ApiResult.Success(Friends())
        assertEquals(RefreshResult.Success, repository.removeFriend(3))
        assertEquals(Friends(), repository.friends.value)

        assertEquals(listOf("request bob", "accept 3", "remove 3"), api.changes)
    }

    @Test
    fun `a request that can't be sent says why`() = runTest {
        for ((failure, expected) in listOf(
            ApiResult.Rejected(404) to FriendRequestResult.UnknownUser,
            ApiResult.Rejected(400) to FriendRequestResult.OwnUsername,
            ApiResult.Rejected(418) to FriendRequestResult.ServerError,
            ApiResult.ServerError to FriendRequestResult.ServerError,
            ApiResult.NetworkError to FriendRequestResult.NetworkError,
            ApiResult.Unauthorized to FriendRequestResult.NotLoggedIn
        )) {
            api.changed = failure
            assertEquals(expected, repository.sendRequest("bob"))
        }
    }

    @Test
    fun `a request counts as sent even if the friends can't be fetched after`() = runTest {
        api.friends = ApiResult.NetworkError

        assertEquals(FriendRequestResult.Success, repository.sendRequest("bob"))
    }

    @Test
    fun `accepting a request that was taken back removes it`() = runTest {
        api.friends = ApiResult.Success(Friends(incomingRequests = listOf(carol)))
        repository.refresh()
        api.changed = ApiResult.Rejected(404)
        api.friends = ApiResult.Success(Friends())

        assertEquals(RefreshResult.Success, repository.acceptRequest(3))

        assertEquals(Friends(), repository.friends.value)
    }

    @Test
    fun `a change that fails says why`() = runTest {
        api.changed = ApiResult.NetworkError

        assertEquals(RefreshResult.NetworkError, repository.acceptRequest(3))
        assertEquals(RefreshResult.NetworkError, repository.removeFriend(3))
    }
}
