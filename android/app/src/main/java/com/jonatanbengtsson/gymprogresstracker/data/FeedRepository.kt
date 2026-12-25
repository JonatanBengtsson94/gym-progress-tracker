package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Something [friend] has logged. */
sealed interface FeedEntry {
    val friend: Friend

    /** When it was completed or measured. */
    val time: Instant

    /** Tells the entry apart from every other. */
    val key: String

    data class Workout(override val friend: Friend, val workout: CompletedWorkout) : FeedEntry {
        override val time get() = workout.completedAt
        override val key get() = "workout ${workout.id}"
    }

    data class Measured(override val friend: Friend, val measurement: Measurement) : FeedEntry {
        override val time get() = measurement.measuredAt
        override val key get() = "measurement ${measurement.id}"
    }
}

/** Part of the feed, newest first. The part after it is the one until [moreUntil], or there is none if that's null. */
data class FeedPage(val entries: List<FeedEntry>, val moreUntil: Instant?)

interface FeedRepository {
    /**
     * Fetches what [friends] have logged, a page at a time: the newest if [until] is null, or those after
     * the page whose [FeedPage.moreUntil] it is. That one's last entries can be on both.
     * [ApiResult.Rejected] with 403 if one of [friends] no longer is a friend.
     */
    suspend fun getPage(friends: List<Friend>, until: Instant?): ApiResult<FeedPage>
}

/** Puts the feed together from the friends' workouts and their measurements. */
class ApiFeedRepository(private val workoutsApi: WorkoutsApi, private val measurementsApi: MeasurementsApi) : FeedRepository {

    override suspend fun getPage(friends: List<Friend>, until: Instant?): ApiResult<FeedPage> = coroutineScope {
        // Asked for nobody's, the backend lists the user's own.
        if (friends.isEmpty()) return@coroutineScope ApiResult.Success(FeedPage(emptyList(), moreUntil = null))

        val friendsById = friends.associateBy { it.userId }
        val workoutsRequest = async { workoutsApi.getWorkoutsOf(friendsById.keys, until, PAGE_SIZE) }
        val measurementsRequest = async { measurementsApi.getMeasurementsOf(friendsById.keys, until, PAGE_SIZE) }
        val workouts = when (val result = workoutsRequest.await()) {
            is ApiResult.Success -> result.value.map { FeedEntry.Workout(friendsById.getValue(it.userId), it.value) }
            is ApiResult.Failure -> return@coroutineScope result
        }
        val measurements = when (val result = measurementsRequest.await()) {
            is ApiResult.Success -> result.value.map { FeedEntry.Measured(friendsById.getValue(it.userId), it.value) }
            is ApiResult.Failure -> return@coroutineScope result
        }
        ApiResult.Success(merge(workouts, measurements, until))
    }

    private fun merge(workouts: List<FeedEntry>, measurements: List<FeedEntry>, until: Instant?): FeedPage {
        // A full list may go on after its last entry, so what comes after that in the feed isn't known yet.
        val knownSince = listOf(workouts, measurements).filter { it.size >= PAGE_SIZE }.maxOfOrNull { it.last().time }
        return FeedPage(
            entries = (workouts + measurements).filter { knownSince == null || it.time >= knownSince }.sortedByDescending { it.time },
            // With a full list from a single moment, the next page would be this one again.
            moreUntil = if (knownSince != null && knownSince == until) knownSince.minus(1, ChronoUnit.MICROS) else knownSince
        )
    }

    companion object {
        /** The most workouts, and the most measurements, to fetch at a time. */
        const val PAGE_SIZE = 30
    }
}
