package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.uuid.Uuid

class ApiWorkoutsRepositoryTest {

    /** Answers each put, after running [onPut], and each delete with the workout's entry in [results], or success when it has none. */
    private class FakeWorkoutsApi : WorkoutsApi {
        val results = mutableMapOf<Uuid, ApiResult<Unit>>()
        val puts = mutableListOf<Pair<Uuid, Uuid>>()
        var workouts: ApiResult<List<CompletedWorkout>> = ApiResult.Success(emptyList())

        val deletes = mutableListOf<Uuid>()
        var onPut: suspend () -> Unit = {}

        override suspend fun getWorkouts() = workouts

        override suspend fun getWorkoutsOf(userIds: Collection<Int>, until: Instant?, limit: Int?) = ApiResult.ServerError

        override suspend fun deleteWorkout(workoutId: Uuid): ApiResult<Unit> {
            deletes += workoutId
            return results[workoutId] ?: ApiResult.Success(Unit)
        }

        override suspend fun putWorkout(workoutId: Uuid, templateId: Uuid, workout: FinishedWorkout): ApiResult<Unit> {
            puts += workoutId to templateId
            onPut()
            return results[workoutId] ?: ApiResult.Success(Unit)
        }
    }

    /** Rejects a template named like one in [existing], ignoring case, as the server does, and lists those. */
    private class FakeTemplatesApi : TemplatesApi {
        val existing = mutableListOf<WorkoutTemplate>()
        var result: ApiResult<Unit>? = null
        val creates = mutableListOf<Pair<Uuid, String>>()

        override suspend fun getTemplates() = ApiResult.Success(existing.toList())

        override suspend fun putTemplate(templateId: Uuid, name: String): ApiResult<Unit> {
            creates += templateId to name
            result?.let { return it }
            if (existing.any { it.id != templateId && it.name.equals(name, ignoreCase = true) }) return ApiResult.Rejected(409)
            return ApiResult.Success(Unit)
        }
    }

    private val workoutsApi = FakeWorkoutsApi()
    private val templatesApi = FakeTemplatesApi()
    private val pushDay = WorkoutTemplate(testId(10), "Push Day", latestWorkout = null)
    private val templatesRepository = FakeTemplatesRepository(listOf(pushDay))
    private val pendingWorkoutsRepository = FakePendingWorkoutsRepository()
    private val workoutDao = FakeWorkoutDao()
    private val repository =
        ApiWorkoutsRepository(workoutsApi, templatesApi, pendingWorkoutsRepository, templatesRepository, workoutDao)

    private val workout = FinishedWorkout(
        name = "Push Day",
        startedAt = Instant.parse("2026-10-04T17:00:00Z"),
        completedAt = Instant.parse("2026-10-04T18:00:00Z"),
        exercises = listOf(
            WorkoutExercise(testId(1), "Squat (Barbell)", listOf(WorkoutSet(5, 100000), WorkoutSet(3, 110000))),
            WorkoutExercise(testId(2), "Bench Press (Barbell)", listOf(WorkoutSet(8, 60000)))
        )
    )
    private val legDay = workout.copy(name = "Leg Day")

    /** A workout on the server under [pushDay], completed [daysAgo] days before [workout]. */
    private fun onServer(id: Int, daysAgo: Long) = CompletedWorkout(
        id = testId(id),
        templateId = pushDay.id,
        name = "Push Day",
        startedAt = workout.startedAt.minus(Duration.ofDays(daysAgo)),
        completedAt = workout.completedAt.minus(Duration.ofDays(daysAgo)),
        exercises = workout.exercises
    )

    private fun pending() = pendingWorkoutsRepository.workouts.value

    @Test
    fun `saving keeps the workout on the device without sending it`() = runTest {
        repository.save(testId(20), workout)

        assertEquals(listOf(testId(20)), pending().map { it.workoutId })
        assertEquals(1, repository.pendingCount.first())
        assertEquals(emptyList<Pair<Uuid, Uuid>>(), workoutsApi.puts)
    }

    @Test
    fun `a workout named like a template is saved under it, ignoring case`() = runTest {
        repository.save(testId(20), workout.copy(name = "push day"))

        assertEquals(PendingWorkout(testId(20), pushDay.id, templateIsNew = false, workout.copy(name = "push day")), pending().single())
    }

    @Test
    fun `a workout with a new name is saved under a new template`() = runTest {
        repository.save(testId(20), legDay)

        val saved = pending().single()
        assertEquals(true, saved.templateIsNew)
        assertNotEquals(pushDay.id, saved.templateId)
    }

    @Test
    fun `a workout named like a template another saved workout created shares it, and it's still new`() = runTest {
        repository.save(testId(20), legDay)
        val created = pending().single().templateId
        // As the real repository does, the template created on the device is listed until it's synced.
        templatesRepository.templates.value = listOf(pushDay, WorkoutTemplate(created, "Leg Day", latestWorkout = null))

        repository.save(testId(21), legDay.copy(name = "LEG DAY"))

        assertEquals(PendingWorkout(testId(21), created, templateIsNew = true, legDay.copy(name = "LEG DAY")), pending()[1])
    }

    @Test
    fun `saving a workout again replaces it`() = runTest {
        repository.save(testId(20), workout)

        repository.save(testId(20), workout.copy(startedAt = Instant.parse("2026-10-04T17:30:00Z")))

        assertEquals(listOf(workout.copy(startedAt = Instant.parse("2026-10-04T17:30:00Z"))), pending().map { it.workout })
    }

    @Test
    fun `sending sends the saved workouts in order under their templates and removes them`() = runTest {
        repository.save(testId(20), workout)
        repository.save(testId(21), workout)

        assertEquals(SyncResult.Success, repository.send())

        assertEquals(listOf(testId(20) to pushDay.id, testId(21) to pushDay.id), workoutsApi.puts)
        assertEquals(emptyList<Pair<Uuid, String>>(), templatesApi.creates)
        assertEquals(emptyList<PendingWorkout>(), pending())
    }

    @Test
    fun `a new template is created before its workout is sent`() = runTest {
        repository.save(testId(20), legDay)
        val created = pending().single().templateId

        repository.send()

        assertEquals(listOf(created to "Leg Day"), templatesApi.creates)
        assertEquals(listOf(testId(20) to created), workoutsApi.puts)
    }

    @Test
    fun `a workout goes under the template the server already has with its name`() = runTest {
        templatesApi.existing += WorkoutTemplate(testId(12), "LEG DAY", latestWorkout = null)
        repository.save(testId(20), legDay)

        assertEquals(SyncResult.Success, repository.send())

        assertEquals(listOf(testId(20) to testId(12)), workoutsApi.puts)
    }

    @Test
    fun `a template rejected for another reason keeps its workout`() = runTest {
        repository.save(testId(20), legDay)
        templatesApi.result = ApiResult.Rejected(409)

        assertEquals(SyncResult.ServerError, repository.send())

        assertEquals(emptyList<Pair<Uuid, Uuid>>(), workoutsApi.puts)
        assertEquals(listOf(testId(20)), pending().map { it.workoutId })
    }

    @Test
    fun `a template that couldn't be created keeps its workout and the others are still sent`() = runTest {
        repository.save(testId(20), legDay)
        repository.save(testId(21), workout)
        templatesApi.result = ApiResult.ServerError

        assertEquals(SyncResult.ServerError, repository.send())

        assertEquals(listOf(testId(21) to pushDay.id), workoutsApi.puts)
        assertEquals(listOf(testId(20)), pending().map { it.workoutId })
    }

    @Test
    fun `a rejected workout is kept and the others are still sent`() = runTest {
        repository.save(testId(20), workout)
        repository.save(testId(21), workout)
        workoutsApi.results[testId(20)] = ApiResult.ServerError

        assertEquals(SyncResult.ServerError, repository.send())

        assertEquals(listOf(testId(20), testId(21)), workoutsApi.puts.map { it.first })
        assertEquals(listOf(testId(20)), pending().map { it.workoutId })
    }

    @Test
    fun `a network error stops sending and keeps the rest`() = runTest {
        repository.save(testId(20), workout)
        repository.save(testId(21), workout)
        workoutsApi.results[testId(20)] = ApiResult.NetworkError

        assertEquals(SyncResult.NetworkError, repository.send())

        assertEquals(listOf(testId(20)), workoutsApi.puts.map { it.first })
        assertEquals(listOf(testId(20), testId(21)), pending().map { it.workoutId })
    }

    @Test
    fun `a network error creating a template stops sending`() = runTest {
        repository.save(testId(20), legDay)
        repository.save(testId(21), workout)
        templatesApi.result = ApiResult.NetworkError

        assertEquals(SyncResult.NetworkError, repository.send())

        assertEquals(emptyList<Pair<Uuid, Uuid>>(), workoutsApi.puts)
        assertEquals(2, pending().size)
    }

    @Test
    fun `an expired session stops sending and keeps the workouts`() = runTest {
        repository.save(testId(20), workout)
        workoutsApi.results[testId(20)] = ApiResult.Unauthorized

        assertEquals(SyncResult.NotLoggedIn, repository.send())

        assertEquals(listOf(testId(20)), pending().map { it.workoutId })
    }

    @Test
    fun `sending nothing sends nothing`() = runTest {
        assertEquals(SyncResult.Success, repository.send())

        assertEquals(emptyList<Pair<Uuid, Uuid>>(), workoutsApi.puts)
    }

    @Test
    fun `completed workouts are newest first, with those waiting to sync among them`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 3), onServer(31, daysAgo = 1), onServer(32, daysAgo = -1)))
        repository.save(testId(20), workout)

        assertEquals(RefreshResult.Success, repository.refresh())

        assertEquals(listOf(testId(32), testId(20), testId(31), testId(30)), repository.completedWorkouts.first().map { it.id })
    }

    @Test
    fun `refreshing replaces the stored workouts with the server's`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 1)))
        repository.refresh()
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(31, daysAgo = 2)))

        repository.refresh()

        assertEquals(listOf(onServer(31, daysAgo = 2)), repository.completedWorkouts.first())
    }

    @Test
    fun `a failed refresh keeps the stored workouts`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 1)))
        repository.refresh()

        val failures = mapOf(
            ApiResult.NetworkError to RefreshResult.NetworkError,
            ApiResult.ServerError to RefreshResult.ServerError,
            ApiResult.Rejected(400) to RefreshResult.ServerError,
            ApiResult.Unauthorized to RefreshResult.NotLoggedIn
        )
        for ((result, expected) in failures) {
            workoutsApi.workouts = result
            assertEquals(expected, repository.refresh())
            assertEquals(listOf(onServer(30, daysAgo = 1)), repository.completedWorkouts.first())
        }
    }

    @Test
    fun `a sent workout stays, with its sets, among the completed ones before the next refresh`() = runTest {
        repository.save(testId(20), workout)
        val beforeSending = repository.completedWorkouts.first()

        repository.send()

        assertEquals(emptyList<PendingWorkout>(), pending())
        assertEquals(listOf(onServer(20, daysAgo = 0)), beforeSending)
        assertEquals(beforeSending, repository.completedWorkouts.first())
    }

    @Test
    fun `a workout both stored and waiting to sync is listed once, as it was last saved`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(20, daysAgo = 1)))
        repository.refresh()

        repository.save(testId(20), workout)

        assertEquals(listOf(onServer(20, daysAgo = 0)), repository.completedWorkouts.first())
    }

    @Test
    fun `completed workouts go by their template's current name`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 1)))
        repository.refresh()

        templatesRepository.rename(pushDay.id, "Chest Day")

        assertEquals(listOf("Chest Day"), repository.completedWorkouts.first().map { it.name })
    }

    private val lighter = listOf(WorkoutExercise(testId(1), "Squat (Barbell)", listOf(WorkoutSet(5, 90000))))

    @Test
    fun `an edited workout gets the new end and exercises at once and is sent under its template`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 1)))
        repository.refresh()

        val stored = onServer(30, daysAgo = 1)
        val edited = stored.copy(completedAt = stored.completedAt.minusSeconds(600), exercises = lighter)
        repository.edit(testId(30), edited.startedAt, edited.completedAt, lighter)

        assertEquals(listOf(edited), repository.completedWorkouts.first())
        assertEquals(1, repository.pendingCount.first())

        assertEquals(SyncResult.Success, repository.send())
        assertEquals(listOf(testId(30) to pushDay.id), workoutsApi.puts)
        assertEquals(emptyList<Pair<Uuid, String>>(), templatesApi.creates)
        assertEquals(listOf(edited), repository.completedWorkouts.first())
        assertEquals(0, repository.pendingCount.first())
    }

    @Test
    fun `editing a workout not yet sent keeps it under its new template`() = runTest {
        repository.save(testId(20), legDay)
        val saved = pending().single()

        repository.edit(testId(20), workout.startedAt, workout.completedAt, lighter)

        assertEquals(listOf(saved.copy(workout = legDay.copy(exercises = lighter))), pending())
    }

    @Test
    fun `editing a workout that doesn't exist does nothing`() = runTest {
        repository.edit(testId(30), workout.startedAt, workout.completedAt, lighter)

        assertEquals(emptyList<PendingWorkout>(), pending())
    }

    @Test
    fun `a workout edited while it's being sent is sent again`() = runTest {
        repository.save(testId(20), workout)
        workoutsApi.onPut = { repository.edit(testId(20), workout.startedAt, workout.completedAt, lighter) }

        repository.send()

        assertEquals(listOf(workout.copy(exercises = lighter)), pending().map { it.workout })
        assertEquals(listOf(lighter), repository.completedWorkouts.first().map { it.exercises })
    }

    @Test
    fun `a deleted workout is gone at once and waits to be deleted from the server`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 1), onServer(31, daysAgo = 2)))
        repository.refresh()

        repository.delete(testId(30))

        assertEquals(listOf(onServer(31, daysAgo = 2)), repository.completedWorkouts.first())
        assertEquals(1, repository.pendingCount.first())

        assertEquals(SyncResult.Success, repository.send())
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(31, daysAgo = 2)))
        repository.refresh()

        assertEquals(listOf(testId(30)), workoutsApi.deletes)
        assertEquals(listOf(onServer(31, daysAgo = 2)), repository.completedWorkouts.first())
        assertEquals(0, repository.pendingCount.first())
    }

    @Test
    fun `a workout deleted before it was sent isn't sent`() = runTest {
        repository.save(testId(20), workout)

        repository.delete(testId(20))
        repository.send()

        assertEquals(emptyList<Pair<Uuid, Uuid>>(), workoutsApi.puts)
        assertEquals(emptyList<CompletedWorkout>(), repository.completedWorkouts.first())
    }

    @Test
    fun `a workout deleted while it's being sent stays deleted`() = runTest {
        repository.save(testId(20), workout)
        workoutsApi.onPut = { repository.delete(testId(20)) }

        repository.send()

        assertEquals(listOf(testId(20)), workoutsApi.deletes)
        assertEquals(emptyList<CompletedWorkout>(), repository.completedWorkouts.first())
    }

    @Test
    fun `a deletion the server fails stays hidden and is sent again`() = runTest {
        workoutsApi.workouts = ApiResult.Success(listOf(onServer(30, daysAgo = 1)))
        repository.refresh()
        repository.delete(testId(30))

        val failures = mapOf(
            ApiResult.ServerError to SyncResult.ServerError,
            ApiResult.Rejected(405) to SyncResult.ServerError,
            ApiResult.NetworkError to SyncResult.NetworkError,
            ApiResult.Unauthorized to SyncResult.NotLoggedIn
        )
        for ((result, expected) in failures) {
            workoutsApi.results[testId(30)] = result
            assertEquals(expected, repository.send())
            repository.refresh()
            assertEquals(emptyList<CompletedWorkout>(), repository.completedWorkouts.first())
            assertEquals(1, repository.pendingCount.first())
        }
        assertEquals(List(4) { testId(30) }, workoutsApi.deletes)
    }

    @Test
    fun `saving a deleted workout again brings it back`() = runTest {
        repository.save(testId(20), workout)
        repository.delete(testId(20))

        repository.save(testId(20), workout)
        repository.send()

        assertEquals(listOf(onServer(20, daysAgo = 0)), repository.completedWorkouts.first())
        assertEquals(emptyList<Uuid>(), workoutsApi.deletes)
    }
}
