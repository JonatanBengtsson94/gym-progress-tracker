package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** How bringing the device and the server up to date went. */
enum class SyncResult {
    Success,
    /** There's no session, or the server ended it. What wasn't done yet is left for next time. */
    NotLoggedIn,
    NetworkError,
    /** The server rejected or failed part of it. The rest was done. */
    ServerError
}

/** Brings the device and the server up to date with each other. */
interface SyncRepository {
    /** How many workouts, template renames, exercise changes and measurements on the device the server hasn't been told about yet. */
    val pendingCount: Flow<Int>

    /**
     * Sends the template renames and the changes to exercises, workouts and measurements, then replaces the stored
     * templates, workouts, exercises and measurements with the server's. Stops at a network error or a missing
     * session, leaving the rest for next time.
     */
    suspend fun sync(): SyncResult
}

class DefaultSyncRepository(
    private val workoutsRepository: WorkoutsRepository,
    private val templatesRepository: TemplatesRepository,
    private val exercisesRepository: ExercisesRepository,
    private val measurementsRepository: MeasurementsRepository
) : SyncRepository {

    override val pendingCount: Flow<Int> = combine(
        workoutsRepository.pendingCount,
        templatesRepository.pendingCount,
        exercisesRepository.pendingCount,
        measurementsRepository.pendingCount
    ) { counts -> counts.sum() }

    override suspend fun sync(): SyncResult {
        var rejected = false
        // Renames go before the workouts, so a workout named like a template's old name doesn't get logged
        // under it, and so do the exercises, as the server rejects a workout with one it doesn't have.
        val sends = listOf(
            templatesRepository::sendRenames,
            exercisesRepository::sendChanges,
            workoutsRepository::send,
            measurementsRepository::sendChanges
        )
        for (send in sends) {
            when (val sent = send()) {
                SyncResult.Success -> {}
                SyncResult.ServerError -> rejected = true
                SyncResult.NetworkError, SyncResult.NotLoggedIn -> return sent
            }
        }
        val refreshes = listOf(
            templatesRepository::refresh,
            workoutsRepository::refresh,
            exercisesRepository::refresh,
            measurementsRepository::refresh
        )
        for (refresh in refreshes) {
            when (refresh()) {
                RefreshResult.Success -> {}
                RefreshResult.ServerError -> rejected = true
                RefreshResult.NetworkError -> return SyncResult.NetworkError
                RefreshResult.NotLoggedIn -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }
}
