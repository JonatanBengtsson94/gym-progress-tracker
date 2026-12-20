package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import kotlin.uuid.Uuid

/**
 * Records each edit, and each save, which suspends until the test completes [saveDone]. Each send suspends until the
 * test completes [sendResult], and each refresh until it completes [refreshResult].
 */
class FakeWorkoutsRepository : WorkoutsRepository {

    data class Edit(val workoutId: Uuid, val startedAt: Instant, val completedAt: Instant, val exercises: List<WorkoutExercise>)

    override val pendingCount = MutableStateFlow(0)
    override val completedWorkouts = MutableStateFlow(emptyList<CompletedWorkout>())
    var saveDone = CompletableDeferred<Unit>()
    val saves = mutableListOf<Pair<Uuid, FinishedWorkout>>()
    val edits = mutableListOf<Edit>()
    var sendResult = CompletableDeferred<SyncResult>()
    var sends = 0
    var refreshResult = CompletableDeferred<RefreshResult>()
    var refreshes = 0

    override suspend fun save(workoutId: Uuid, workout: FinishedWorkout) {
        saves += workoutId to workout
        saveDone.await()
    }

    override suspend fun edit(workoutId: Uuid, startedAt: Instant, completedAt: Instant, exercises: List<WorkoutExercise>) {
        edits += Edit(workoutId, startedAt, completedAt, exercises)
    }

    override suspend fun delete(workoutId: Uuid) {
        completedWorkouts.value = completedWorkouts.value.filter { it.id != workoutId }
    }

    override suspend fun send(): SyncResult {
        sends++
        return sendResult.await()
    }

    override suspend fun refresh(): RefreshResult {
        refreshes++
        return refreshResult.await()
    }
}
