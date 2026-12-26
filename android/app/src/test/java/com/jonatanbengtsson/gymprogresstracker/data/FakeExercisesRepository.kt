package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.uuid.Uuid

/**
 * Keeps the exercises in memory, adding the created ones with the ids testId(100), testId(101) and so on.
 * Each refresh suspends until the test completes [refreshResult], and each sending of the changes until
 * it completes [sendChangesResult]. Counts the fetches of the global exercises.
 */
class FakeExercisesRepository(exercises: List<Exercise> = emptyList()) : ExercisesRepository {

    override val exercises = MutableStateFlow(exercises)
    override val ownExerciseIds = MutableStateFlow(emptySet<Uuid>())
    override val pendingCount = MutableStateFlow(0)
    var refreshResult = CompletableDeferred<RefreshResult>()
    var refreshes = 0
    var sendChangesResult = CompletableDeferred<SyncResult>()
    var changeSends = 0
    var globalFetches = 0

    /** The deleted exercises that were in a workout that wasn't saved yet. */
    val deletedInUnsavedWorkout = mutableListOf<Uuid>()
    private var nextId = 100

    override suspend fun create(name: String): Exercise? {
        if (name.isBlank()) return null
        return exercises.value.find { it.name.equals(name, ignoreCase = true) }
            ?: Exercise(testId(nextId++), name).also {
                exercises.value += it
                ownExerciseIds.value += it.id
            }
    }

    override suspend fun rename(exerciseId: Uuid, name: String) {
        exercises.value = exercises.value.map { if (it.id == exerciseId) it.copy(name = name) else it }
    }

    override suspend fun delete(exerciseId: Uuid, isInUnsavedWorkout: Boolean) {
        if (isInUnsavedWorkout) deletedInUnsavedWorkout += exerciseId
        exercises.value = exercises.value.filter { it.id != exerciseId }
        ownExerciseIds.value -= exerciseId
    }

    override suspend fun sendChanges(): SyncResult {
        changeSends++
        return sendChangesResult.await()
    }

    override suspend fun fetchGlobalIfNoneStored() {
        globalFetches++
    }

    override suspend fun refresh(): RefreshResult {
        refreshes++
        return refreshResult.await()
    }
}
