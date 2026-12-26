package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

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

    /** Answers with [workouts] when asked for all of one user's. */
    private class FakeWorkoutsApi : WorkoutsApi {
        var workouts: ApiResult<List<CompletedWorkout>> = ApiResult.Success(emptyList())

        override suspend fun getWorkoutsOf(
            userIds: Collection<Int>,
            until: Instant?,
            limit: Int?
        ): ApiResult<List<LoggedBy<CompletedWorkout>>> {
            assertEquals(null to null, until to limit)
            return when (val result = workouts) {
                is ApiResult.Success -> ApiResult.Success(result.value.map { LoggedBy(userIds.single(), it) })
                is ApiResult.Failure -> result
            }
        }

        override suspend fun getWorkouts() = ApiResult.ServerError
        override suspend fun putWorkout(workoutId: Uuid, templateId: Uuid, workout: FinishedWorkout) = ApiResult.ServerError
        override suspend fun deleteWorkout(workoutId: Uuid) = ApiResult.ServerError
    }

    /** Answers with [measurements] when asked for all of one user's. */
    private class FakeMeasurementsApi : MeasurementsApi {
        var measurements: ApiResult<List<Measurement>> = ApiResult.Success(emptyList())

        override suspend fun getMeasurementsOf(
            userIds: Collection<Int>,
            until: Instant?,
            limit: Int?
        ): ApiResult<List<LoggedBy<Measurement>>> {
            assertEquals(null to null, until to limit)
            return when (val result = measurements) {
                is ApiResult.Success -> ApiResult.Success(result.value.map { LoggedBy(userIds.single(), it) })
                is ApiResult.Failure -> result
            }
        }

        override suspend fun getMeasurements() = ApiResult.ServerError
        override suspend fun putMeasurement(measurement: Measurement) = ApiResult.ServerError
        override suspend fun deleteMeasurement(measurementId: Uuid) = ApiResult.ServerError
    }

    private val weight = Measurement(testId(30), Instant.parse("2026-10-04T06:30:00Z"), mapOf(MeasurementType.Weight to 82_500))
    private val pushDay = CompletedWorkout(
        id = testId(20),
        templateId = testId(10),
        name = "Push Day",
        startedAt = Instant.parse("2026-10-04T17:00:00Z"),
        completedAt = Instant.parse("2026-10-04T18:00:00Z"),
        exercises = emptyList()
    )

    private val api = FakeFriendsApi()
    private val workoutsApi = FakeWorkoutsApi()
    private val measurementsApi = FakeMeasurementsApi()
    private val repository = ApiFriendsRepository(api, workoutsApi, measurementsApi)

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

    private suspend fun workoutsOf(friend: Friend) = repository.workouts(friend.userId).first()

    private suspend fun measurementsOf(friend: Friend) = repository.measurements(friend.userId).first()

    @Test
    fun `each friend's workouts are kept apart once fetched`() = runTest {
        assertNull(workoutsOf(bob))

        workoutsApi.workouts = ApiResult.Success(listOf(pushDay))
        assertEquals(FriendFetchResult.Success, repository.refreshWorkouts(2))
        assertEquals(listOf(pushDay), workoutsOf(bob))
        assertNull(workoutsOf(carol))
    }

    @Test
    fun `workouts are kept when fetching them fails`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(pushDay))
        repository.refreshWorkouts(2)

        for ((failure, expected) in listOf(
            ApiResult.NetworkError to FriendFetchResult.NetworkError,
            ApiResult.Unauthorized to FriendFetchResult.NotLoggedIn,
            ApiResult.ServerError to FriendFetchResult.ServerError,
            ApiResult.Rejected(404) to FriendFetchResult.ServerError
        )) {
            workoutsApi.workouts = failure
            assertEquals(expected, repository.refreshWorkouts(2))
            assertEquals(listOf(pushDay), workoutsOf(bob))
        }
    }

    @Test
    fun `measurements are kept apart by friend, also when fetching them fails`() = runTest {
        assertNull(measurementsOf(bob))

        measurementsApi.measurements = ApiResult.Success(listOf(weight))
        assertEquals(FriendFetchResult.Success, repository.refreshMeasurements(2))
        measurementsApi.measurements = ApiResult.NetworkError
        assertEquals(FriendFetchResult.NetworkError, repository.refreshMeasurements(2))

        assertEquals(listOf(weight), measurementsOf(bob))
        assertNull(measurementsOf(carol))
    }

    @Test
    fun `what a friend logged is forgotten once the server says they aren't one`() = runTest {
        for (refresh in listOf(repository::refreshWorkouts, repository::refreshMeasurements)) {
            workoutsApi.workouts = ApiResult.Success(listOf(pushDay))
            measurementsApi.measurements = ApiResult.Success(listOf(weight))
            repository.refreshWorkouts(2)
            repository.refreshMeasurements(2)
            workoutsApi.workouts = ApiResult.Rejected(403)
            measurementsApi.measurements = ApiResult.Rejected(403)

            assertEquals(FriendFetchResult.NotFriends, refresh(2))

            assertNull(workoutsOf(bob))
            assertNull(measurementsOf(bob))
        }
    }

    @Test
    fun `only the friend's workouts are forgotten`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(pushDay))
        repository.refreshWorkouts(2)
        repository.refreshWorkouts(3)

        repository.forgetWorkouts(2)

        assertNull(workoutsOf(bob))
        assertEquals(listOf(pushDay), workoutsOf(carol))
    }

    @Test
    fun `what a friend logged is forgotten once they're removed`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(pushDay))
        measurementsApi.measurements = ApiResult.Success(listOf(weight))
        repository.refreshWorkouts(2)
        repository.refreshMeasurements(2)

        api.changed = ApiResult.NetworkError
        repository.removeFriend(2)
        assertEquals(listOf(pushDay), workoutsOf(bob))
        assertEquals(listOf(weight), measurementsOf(bob))

        api.changed = ApiResult.Success(Unit)
        repository.removeFriend(2)
        assertNull(workoutsOf(bob))
        assertNull(measurementsOf(bob))
    }
}
