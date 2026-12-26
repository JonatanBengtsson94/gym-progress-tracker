package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.ApiFeedRepository.Companion.PAGE_SIZE
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import kotlin.uuid.Uuid

class ApiFeedRepositoryTest {

    /** Has [items], which are listed the way the backend does, or fails with [failure]. */
    private class FakeList<T>(private val time: (T) -> Instant) {
        var items = emptyList<LoggedBy<T>>()
        var failure: ApiResult.Failure? = null
        val requests = mutableListOf<Set<Int>>()

        fun get(userIds: Collection<Int>, until: Instant?, limit: Int?): ApiResult<List<LoggedBy<T>>> {
            requests += userIds.toSet()
            return failure ?: ApiResult.Success(
                items.filter { it.userId in userIds && (until == null || time(it.value) <= until) }
                    .sortedByDescending { time(it.value) }
                    .take(limit ?: Int.MAX_VALUE)
            )
        }
    }

    private val workouts = FakeList<CompletedWorkout> { it.completedAt }
    private val measurements = FakeList<Measurement> { it.measuredAt }

    private val workoutsApi = object : WorkoutsApi {
        override suspend fun getWorkouts() = ApiResult.ServerError
        override suspend fun getWorkoutsOf(userIds: Collection<Int>, until: Instant?, limit: Int?) = workouts.get(userIds, until, limit)
        override suspend fun putWorkout(workoutId: Uuid, templateId: Uuid, workout: FinishedWorkout) = ApiResult.ServerError
        override suspend fun deleteWorkout(workoutId: Uuid) = ApiResult.ServerError
    }
    private val measurementsApi = object : MeasurementsApi {
        override suspend fun getMeasurements() = ApiResult.ServerError
        override suspend fun getMeasurementsOf(userIds: Collection<Int>, until: Instant?, limit: Int?) =
            measurements.get(userIds, until, limit)
        override suspend fun putMeasurement(measurement: Measurement) = ApiResult.ServerError
        override suspend fun deleteMeasurement(measurementId: Uuid) = ApiResult.ServerError
    }
    private val repository = ApiFeedRepository(workoutsApi, measurementsApi)

    private val bob = Friend(2, "bob", "Bob", "Brown")
    private val carol = Friend(3, "carol", "Carol", "Clark")
    private val friends = listOf(bob, carol)

    private fun at(minute: Int): Instant = Instant.parse("2026-10-04T00:00:00Z").plusSeconds(60L * minute)

    private fun workout(id: Int, minute: Int) =
        CompletedWorkout(testId(id), testId(1000), "Push Day", at(minute - 60), at(minute), exercises = emptyList())

    private fun measurement(id: Int, minute: Int) = Measurement(testId(id), at(minute), mapOf(MeasurementType.Weight to 82_500))

    /** Every page until there are no more. */
    private suspend fun allPages(): List<FeedPage> {
        val pages = mutableListOf<FeedPage>()
        do {
            pages += (repository.getPage(friends, pages.lastOrNull()?.moreUntil) as ApiResult.Success).value
        } while (pages.last().moreUntil != null && pages.size < 20)
        return pages
    }

    private fun assertHasEverything(pages: List<FeedPage>) {
        assertNull(pages.last().moreUntil)
        val entries = pages.flatMap { it.entries }.distinctBy { it.key }
        assertEquals(entries.sortedByDescending { it.time }, entries)
        val expected = workouts.items.map { "workout ${it.value.id}" } + measurements.items.map { "measurement ${it.value.id}" }
        assertEquals(expected.toSet(), entries.map { it.key }.toSet())
    }

    @Test
    fun `workouts and measurements are combined, newest first`() = runTest {
        workouts.items = listOf(LoggedBy(2, workout(1, minute = 40)), LoggedBy(3, workout(2, minute = 20)))
        measurements.items = listOf(LoggedBy(3, measurement(1, minute = 30)), LoggedBy(2, measurement(2, minute = 10)))

        val expected = FeedPage(
            entries = listOf(
                FeedEntry.Workout(bob, workout(1, minute = 40)),
                FeedEntry.Measured(carol, measurement(1, minute = 30)),
                FeedEntry.Workout(carol, workout(2, minute = 20)),
                FeedEntry.Measured(bob, measurement(2, minute = 10))
            ),
            moreUntil = null
        )
        assertEquals(ApiResult.Success(expected), repository.getPage(friends, until = null))
        assertEquals(listOf(setOf(2, 3)), workouts.requests)
        assertEquals(listOf(setOf(2, 3)), measurements.requests)
    }

    @Test
    fun `without friends nothing is fetched`() = runTest {
        assertEquals(ApiResult.Success(FeedPage(emptyList(), moreUntil = null)), repository.getPage(emptyList(), until = null))

        assertEquals(emptyList<Set<Int>>(), workouts.requests + measurements.requests)
    }

    @Test
    fun `a page ends where one of the lists isn't known any further`() = runTest {
        workouts.items = List(PAGE_SIZE + 1) { LoggedBy(2, workout(it, minute = 1000 - it)) }
        measurements.items = listOf(LoggedBy(3, measurement(1, minute = 1000)), LoggedBy(3, measurement(2, minute = 1)))

        val pages = allPages()

        assertEquals(at(1000 - PAGE_SIZE + 1), pages.first().moreUntil)
        assertEquals(PAGE_SIZE + 1, pages.first().entries.size)
        assertEquals(2, pages.size)
        assertHasEverything(pages)
    }

    @Test
    fun `the pages have everything when both lists are long`() = runTest {
        workouts.items = List(100) { LoggedBy(2, workout(it, minute = 5 * it)) }
        // Many at the same time, also as a workout.
        measurements.items = List(100) { LoggedBy(3, measurement(it, minute = 10 * (it / 7))) }

        assertHasEverything(allPages())
    }

    @Test
    fun `a page that is all from the same time isn't the last`() = runTest {
        workouts.items = List(PAGE_SIZE) { LoggedBy(2, workout(it, minute = 20)) } + LoggedBy(2, workout(PAGE_SIZE, minute = 10))
        measurements.items = listOf(LoggedBy(3, measurement(1, minute = 15)))

        assertHasEverything(allPages())
    }

    @Test
    fun `if either can't be fetched, neither can the page`() = runTest {
        workouts.items = listOf(LoggedBy(2, workout(1, minute = 40)))
        measurements.failure = ApiResult.Rejected(403)
        assertEquals(ApiResult.Rejected(403), repository.getPage(friends, until = null))

        measurements.failure = null
        workouts.failure = ApiResult.NetworkError
        assertEquals(ApiResult.NetworkError, repository.getPage(friends, until = null))
    }
}
