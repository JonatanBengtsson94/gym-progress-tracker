package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.uuid.Uuid

/**
 * Records each save, which suspends until the test completes [saveDone], and each deletion. Sending and
 * refreshing return at once with [sendResult] and [refreshResult].
 */
class FakeMeasurementsRepository : MeasurementsRepository {
    override val pendingCount = MutableStateFlow(0)
    override val measurements = MutableStateFlow(emptyList<Measurement>())
    val saveDone = CompletableDeferred<Unit>()
    val saves = mutableListOf<Measurement>()
    val deletions = mutableListOf<Uuid>()
    var sendResult = SyncResult.Success
    var sends = 0
    var refreshResult = RefreshResult.Success
    var refreshes = 0

    override suspend fun save(measurement: Measurement) {
        saves += measurement
        saveDone.await()
    }

    override suspend fun delete(measurementId: Uuid) {
        deletions += measurementId
    }

    override suspend fun sendChanges(): SyncResult {
        sends++
        return sendResult
    }

    override suspend fun refresh(): RefreshResult {
        refreshes++
        return refreshResult
    }
}
