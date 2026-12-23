package com.jonatanbengtsson.gymprogresstracker.data

import com.jonatanbengtsson.gymprogresstracker.data.local.MeasurementDao
import com.jonatanbengtsson.gymprogresstracker.data.local.MeasurementEntity
import com.jonatanbengtsson.gymprogresstracker.data.local.PendingMeasurementEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.uuid.Uuid

/** Keeps the measurements in memory. */
class FakeMeasurementDao : MeasurementDao {
    val stored = MutableStateFlow(emptyList<MeasurementEntity>())
    val pending = MutableStateFlow(emptyList<PendingMeasurementEntity>())

    override fun observeMeasurements() = combine(stored, pending) { stored, pending ->
        val changedIds = pending.map { it.measurement.measurementId }.toSet()
        (stored.filter { it.measurementId !in changedIds } + pending.filter { !it.isDeleted }.map { it.measurement })
            .sortedByDescending { it.measuredAt }
    }

    override fun observePending() = pending.map { all -> all.sortedBy { it.measurement.measuredAt } }

    override suspend fun upsertPending(change: PendingMeasurementEntity) {
        deletePending(change.measurement.measurementId)
        pending.update { it + change }
    }

    override suspend fun getPending(measurementId: Uuid) = pending.value.find { it.measurement.measurementId == measurementId }

    override suspend fun deletePending(measurementId: Uuid) {
        pending.update { all -> all.filter { it.measurement.measurementId != measurementId } }
    }

    override suspend fun deleteStored(measurementId: Uuid) {
        stored.update { all -> all.filter { it.measurementId != measurementId } }
    }

    override suspend fun deleteAllStored() {
        stored.value = emptyList()
    }

    override suspend fun insertStored(measurements: List<MeasurementEntity>) {
        stored.update { it + measurements }
    }
}
