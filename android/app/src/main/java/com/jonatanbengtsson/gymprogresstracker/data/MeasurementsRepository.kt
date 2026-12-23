package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.MeasurementDao
import com.jonatanbengtsson.gymprogresstracker.data.local.MeasurementEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.PendingMeasurementEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.uuid.Uuid

/** The user's measurements, saved and deleted on the device and sent to the server by [sendChanges]. */
interface MeasurementsRepository {
    /** How many measurements were saved or deleted on the device without the server having been told yet. */
    val pendingCount: Flow<Int>

    /** Newest first, including the changes not sent yet. */
    val measurements: Flow<List<Measurement>>

    /** Saves [measurement] on the device, replacing one saved before under the same id. */
    suspend fun save(measurement: Measurement)

    /** Deletes the measurement [measurementId] on the device. */
    suspend fun delete(measurementId: Uuid)

    /**
     * Sends the saved and deleted measurements to the server, oldest first. Stops at the first network error,
     * leaving the rest for next time. [SyncResult.ServerError] means the server rejected at least one; the
     * others were sent.
     */
    suspend fun sendChanges(): SyncResult

    /** Replaces the stored measurements that have been sent with the server's. They're kept as they are if that fails. */
    suspend fun refresh(): RefreshResult
}

class RoomMeasurementsRepository(private val api: MeasurementsApi, private val dao: MeasurementDao) : MeasurementsRepository {

    override val pendingCount: Flow<Int> = dao.observePending().map { it.size }

    override val measurements: Flow<List<Measurement>> = dao.observeMeasurements().map { all ->
        all.map { Measurement(it.measurementId, it.measuredAt, it.values) }
    }

    override suspend fun save(measurement: Measurement) {
        dao.upsertPending(PendingMeasurementEntity(measurement.toEntity(), isDeleted = false))
    }

    override suspend fun delete(measurementId: Uuid) {
        val measurement = measurements.first().find { it.id == measurementId } ?: return
        // One that was never synced is sent as deleted too, as the server may have it without its answer having arrived.
        dao.upsertPending(PendingMeasurementEntity(measurement.toEntity(), isDeleted = true))
    }

    override suspend fun sendChanges(): SyncResult {
        var rejected = false
        for (change in dao.observePending().first()) {
            val (measurementId, measuredAt, values) = change.measurement
            val sent = if (change.isDeleted) {
                api.deleteMeasurement(measurementId)
            } else {
                api.putMeasurement(Measurement(measurementId, measuredAt, values))
            }
            when (sent) {
                is ApiResult.Success -> dao.applyPending(change)
                ApiResult.ServerError, is ApiResult.Rejected -> rejected = true
                ApiResult.NetworkError -> return SyncResult.NetworkError
                ApiResult.Unauthorized -> return SyncResult.NotLoggedIn
            }
        }
        return if (rejected) SyncResult.ServerError else SyncResult.Success
    }

    override suspend fun refresh(): RefreshResult = when (val result = api.getMeasurements()) {
        is ApiResult.Success -> {
            dao.replaceStored(result.value.map { it.toEntity() })
            RefreshResult.Success
        }
        ApiResult.Unauthorized -> RefreshResult.NotLoggedIn
        ApiResult.NetworkError -> RefreshResult.NetworkError
        ApiResult.ServerError, is ApiResult.Rejected -> RefreshResult.ServerError
    }

    private fun Measurement.toEntity() = MeasurementEntity(id, measuredAt, values)
}
