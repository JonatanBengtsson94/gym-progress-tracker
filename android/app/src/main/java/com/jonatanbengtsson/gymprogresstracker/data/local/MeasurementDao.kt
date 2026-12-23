package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

@Dao
interface MeasurementDao {

    /** The stored measurements with the pending changes made to them, newest first. */
    @Query(
        """
        SELECT measurement_id, measured_at, measured_values FROM pending_measurement WHERE NOT is_deleted
        UNION ALL
        SELECT measurement_id, measured_at, measured_values FROM measurement
        WHERE measurement_id NOT IN (SELECT measurement_id FROM pending_measurement)
        ORDER BY measured_at DESC, measurement_id DESC
        """
    )
    fun observeMeasurements(): Flow<List<MeasurementEntity>>

    /** Oldest first. */
    @Query("SELECT * FROM pending_measurement ORDER BY measured_at, measurement_id")
    fun observePending(): Flow<List<PendingMeasurementEntity>>

    @Upsert
    suspend fun upsertPending(change: PendingMeasurementEntity)

    /** Makes [change] to the stored measurements. It stops being pending, unless it has been changed again. */
    @Transaction
    suspend fun applyPending(change: PendingMeasurementEntity) {
        val measurementId = change.measurement.measurementId
        deleteStored(measurementId)
        if (!change.isDeleted) insertStored(listOf(change.measurement))
        if (getPending(measurementId) == change) deletePending(measurementId)
    }

    /** Replaces every stored measurement with [measurements]. The pending changes stay. */
    @Transaction
    suspend fun replaceStored(measurements: List<MeasurementEntity>) {
        deleteAllStored()
        insertStored(measurements)
    }

    @Query("SELECT * FROM pending_measurement WHERE measurement_id = :measurementId")
    suspend fun getPending(measurementId: Uuid): PendingMeasurementEntity?

    @Query("DELETE FROM pending_measurement WHERE measurement_id = :measurementId")
    suspend fun deletePending(measurementId: Uuid)

    @Query("DELETE FROM measurement WHERE measurement_id = :measurementId")
    suspend fun deleteStored(measurementId: Uuid)

    @Query("DELETE FROM measurement")
    suspend fun deleteAllStored()

    @Insert
    suspend fun insertStored(measurements: List<MeasurementEntity>)
}
