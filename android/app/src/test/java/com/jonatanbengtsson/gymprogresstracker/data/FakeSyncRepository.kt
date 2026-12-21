package com.jonatanbengtsson.gymprogresstracker.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** Each sync suspends until the test completes [syncResult]. */
class FakeSyncRepository : SyncRepository {

    override val pendingCount = MutableStateFlow(0)

    var syncResult = CompletableDeferred<SyncResult>()
    var syncs = 0

    override suspend fun sync(): SyncResult {
        syncs++
        return syncResult.await()
    }
}
