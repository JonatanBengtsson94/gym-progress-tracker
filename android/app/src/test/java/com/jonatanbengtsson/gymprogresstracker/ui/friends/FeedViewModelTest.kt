package com.jonatanbengtsson.gymprogresstracker.ui.friends

import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.ApiResult
import com.jonatanbengtsson.gymprogresstracker.data.FakeFriendsRepository
import com.jonatanbengtsson.gymprogresstracker.data.FakeSessionRepository
import com.jonatanbengtsson.gymprogresstracker.data.FeedEntry
import com.jonatanbengtsson.gymprogresstracker.data.FeedPage
import com.jonatanbengtsson.gymprogresstracker.data.FeedRepository
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.data.Friends
import com.jonatanbengtsson.gymprogresstracker.data.Measurement
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.RefreshResult
import com.jonatanbengtsson.gymprogresstracker.data.SessionState
import com.jonatanbengtsson.gymprogresstracker.data.testId
import com.jonatanbengtsson.gymprogresstracker.ui.login.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class FeedViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** Records whose entries are asked for and until when, and suspends until the test completes [result]. */
    private class FakeFeedRepository : FeedRepository {
        var result = CompletableDeferred<ApiResult<FeedPage>>()
        val requests = mutableListOf<Pair<List<Friend>, Instant?>>()

        override suspend fun getPage(friends: List<Friend>, until: Instant?): ApiResult<FeedPage> {
            requests += friends to until
            return result.await()
        }
    }

    private val bob = Friend(2, "bob", "Bob", "Brown")
    private val carol = Friend(3, "carol", "Carol", "Clark")
    private val sessionRepository = FakeSessionRepository(SessionState.LoggedIn("session-123", "alice"))
    private val friendsRepository = FakeFriendsRepository().apply {
        friends.value = Friends(friends = listOf(bob))
        updateResult.complete(RefreshResult.Success)
    }
    private val feedRepository = FakeFeedRepository()

    // Created lazily so each test can set up the fakes first.
    private val viewModel by lazy { FeedViewModel(sessionRepository, friendsRepository, feedRepository) }

    private val noon = Instant.parse("2026-10-04T12:00:00Z")
    private val morning = Instant.parse("2026-10-04T07:00:00Z")

    private fun entry(id: Int) = FeedEntry.Measured(bob, Measurement(testId(id), morning, mapOf(MeasurementType.Weight to 82_500)))

    /** Completes the fetch under way, leaving the next one to wait. */
    private fun finishFetch(result: ApiResult<FeedPage>) {
        val fetch = feedRepository.result
        feedRepository.result = CompletableDeferred()
        fetch.complete(result)
    }

    private fun page(vararg entries: FeedEntry, moreUntil: Instant? = null) = ApiResult.Success(FeedPage(entries.toList(), moreUntil))

    @Test
    fun `fetches the friends and their newest entries at the start`() {
        friendsRepository.friends.value = null
        friendsRepository.updateResult = CompletableDeferred()
        assertEquals(FeedUiState(isLoggedIn = true, isRefreshing = true), viewModel.uiState)
        assertEquals(listOf("refresh"), friendsRepository.calls)
        assertEquals(emptyList<Pair<List<Friend>, Instant?>>(), feedRepository.requests)

        friendsRepository.friends.value = Friends(friends = listOf(bob))
        friendsRepository.updateResult.complete(RefreshResult.Success)
        finishFetch(page(entry(1), moreUntil = noon))

        assertEquals(FeedUiState(isLoggedIn = true, entries = listOf(entry(1)), moreUntil = noon), viewModel.uiState)
        assertEquals(listOf(listOf(bob) to null), feedRepository.requests)
        assertEquals(listOf("refresh"), friendsRepository.calls)
    }

    @Test
    fun `fetches nothing until the user has logged in`() {
        sessionRepository.session.value = SessionState.LoggedOut("alice")
        viewModel.refresh()
        assertEquals(FeedUiState(), viewModel.uiState)
        assertEquals(emptyList<String>(), friendsRepository.calls)

        sessionRepository.session.value = SessionState.LoggedIn("session-123", "alice")

        assertEquals(FeedUiState(isLoggedIn = true, isRefreshing = true), viewModel.uiState)
    }

    @Test
    fun `the friends of the last user aren't asked about after a new login`() {
        viewModel
        finishFetch(page(entry(1)))
        sessionRepository.session.value = SessionState.LoggedOut("alice")
        friendsRepository.updateResult = CompletableDeferred()

        sessionRepository.session.value = SessionState.LoggedIn("session-456", "dave")
        assertEquals(1, feedRepository.requests.size)
        friendsRepository.friends.value = Friends(friends = listOf(carol))
        friendsRepository.updateResult.complete(RefreshResult.Success)

        assertEquals(listOf(listOf(bob) to null, listOf(carol) to null), feedRepository.requests)
    }

    @Test
    fun `the entries are gone once the session ends`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))
        viewModel.loadMore()

        sessionRepository.session.value = SessionState.LoggedOut("alice")
        finishFetch(page(entry(2)))

        assertEquals(FeedUiState(), viewModel.uiState)
    }

    @Test
    fun `more entries are added until there are none left`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))

        viewModel.loadMore()
        viewModel.loadMore()
        // The last entry of a page can be on the next one too.
        finishFetch(page(entry(1), entry(2), moreUntil = morning))
        viewModel.loadMore()
        finishFetch(page(entry(3)))
        viewModel.loadMore()

        assertEquals(FeedUiState(isLoggedIn = true, entries = listOf(entry(1), entry(2), entry(3))), viewModel.uiState)
        assertEquals(listOf(listOf(bob) to null, listOf(bob) to noon, listOf(bob) to morning), feedRepository.requests)
    }

    @Test
    fun `refreshing starts over, also while more entries are being fetched`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))
        viewModel.loadMore()
        val more = feedRepository.result
        feedRepository.result = CompletableDeferred()

        viewModel.refresh()
        more.complete(page(entry(2)))
        assertEquals(FeedUiState(isLoggedIn = true, entries = listOf(entry(1)), moreUntil = noon, isRefreshing = true), viewModel.uiState)

        finishFetch(page(entry(3), entry(1), moreUntil = morning))
        assertEquals(FeedUiState(isLoggedIn = true, entries = listOf(entry(3), entry(1)), moreUntil = morning), viewModel.uiState)
    }

    @Test
    fun `fetches again when the friends change`() {
        viewModel
        finishFetch(page())

        friendsRepository.friends.value = Friends(friends = listOf(bob, carol))
        assertTrue(viewModel.uiState.isRefreshing)
        finishFetch(page(entry(1)))
        friendsRepository.friends.value = Friends(friends = listOf(bob, carol), sentRequests = listOf(Friend(4, "dave", "Dave", "Dahl")))

        assertEquals(FeedUiState(isLoggedIn = true, entries = listOf(entry(1))), viewModel.uiState)
        assertEquals(listOf(listOf(bob) to null, listOf(bob, carol) to null), feedRepository.requests)
        assertEquals(listOf("refresh"), friendsRepository.calls)
    }

    @Test
    fun `starts over without a friend who has ended the friendship`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))
        viewModel.loadMore()
        friendsRepository.updateResult = CompletableDeferred()

        finishFetch(ApiResult.Rejected(403))
        assertTrue(viewModel.uiState.isRefreshing)
        friendsRepository.friends.value = Friends()
        friendsRepository.updateResult.complete(RefreshResult.Success)
        finishFetch(page())

        assertEquals(FeedUiState(isLoggedIn = true, entries = emptyList()), viewModel.uiState)
        assertEquals(emptyList<Friend>() to null, feedRepository.requests.last())
    }

    @Test
    fun `a failure keeps the entries and shows why until the next try`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))
        val shown = viewModel.uiState

        for ((failure, message) in listOf(
            ApiResult.NetworkError to R.string.friends_error_network,
            ApiResult.ServerError to R.string.friends_error_server,
            ApiResult.Rejected(404) to R.string.friends_error_server
        )) {
            viewModel.refresh()
            assertNull(viewModel.uiState.errorMessage)
            finishFetch(failure)
            assertEquals(shown.copy(errorMessage = message), viewModel.uiState)
        }
    }

    @Test
    fun `a failure to fetch the friends keeps the entries and shows why`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))
        val shown = viewModel.uiState

        for ((failure, message) in listOf(
            RefreshResult.NetworkError to R.string.friends_error_network,
            RefreshResult.ServerError to R.string.friends_error_server
        )) {
            friendsRepository.updateResult = CompletableDeferred(failure)
            viewModel.refresh()
            assertEquals(shown.copy(errorMessage = message), viewModel.uiState)
        }
        assertEquals(1, feedRepository.requests.size)
    }

    @Test
    fun `a failure to fetch more entries can be retried`() {
        viewModel
        finishFetch(page(entry(1), moreUntil = noon))
        viewModel.loadMore()
        finishFetch(ApiResult.NetworkError)
        assertEquals(R.string.friends_error_network, viewModel.uiState.moreErrorMessage)

        viewModel.loadMore()
        assertNull(viewModel.uiState.moreErrorMessage)
        finishFetch(page(entry(2)))

        assertEquals(FeedUiState(isLoggedIn = true, entries = listOf(entry(1), entry(2))), viewModel.uiState)
    }

    @Test
    fun `an opened workout is fetched even if the friend's workouts are in memory`() {
        friendsRepository.workouts.value = emptyList()

        viewModel.prepareToOpenWorkout(2)

        assertNull(friendsRepository.workouts.value)
        assertEquals("forget 2", friendsRepository.calls.last())
    }
}
