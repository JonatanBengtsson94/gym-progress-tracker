package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import java.time.Instant
import kotlin.uuid.Uuid

/** A measurement the server has. */
@Entity(tableName = "measurement")
data class MeasurementEntity(
    @PrimaryKey @ColumnInfo(name = "measurement_id") val measurementId: Uuid,
    @ColumnInfo(name = "measured_at") val measuredAt: Instant,
    /** In grams or millimeters depending on the type. */
    @ColumnInfo(name = "measured_values") val values: Map<MeasurementType, Int>
)

/** A measurement saved, or deleted if [isDeleted], on the device without the server having been told. */
@Entity(tableName = "pending_measurement", primaryKeys = ["measurement_id"])
data class PendingMeasurementEntity(
    @Embedded val measurement: MeasurementEntity,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean
)
