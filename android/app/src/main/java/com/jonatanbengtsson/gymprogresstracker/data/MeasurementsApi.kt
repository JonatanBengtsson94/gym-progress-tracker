package com.jonatanbengtsson.gymprogresstracker.data

import kotlin.uuid.Uuid

interface MeasurementsApi {
    /** Lists the user's measurements, newest first. */
    suspend fun getMeasurements(): ApiResult<List<Measurement>>

    /**
     * Makes the user's measurement with the id of [measurement] match it, creating it if it doesn't exist
     * yet, so sending the same measurement again changes nothing.
     */
    suspend fun putMeasurement(measurement: Measurement): ApiResult<Unit>

    /** Deletes the user's measurement [measurementId], if there is one. */
    suspend fun deleteMeasurement(measurementId: Uuid): ApiResult<Unit>
}

class HttpMeasurementsApi(private val client: ApiClient) : MeasurementsApi {

    override suspend fun getMeasurements(): ApiResult<List<Measurement>> = client.send("GET", "/measurements") { json ->
        json.getJSONArray("measurements").objects().map { measurement ->
            Measurement(
                id = Uuid.parse(measurement.getString("measurement_id")),
                measuredAt = parseTimestamp(measurement.getString("measured_at")),
                values = measurement.toMeasurementValues()
            )
        }
    }

    override suspend fun putMeasurement(measurement: Measurement): ApiResult<Unit> {
        val body = measurement.values.toJson().put("measured_at", measurement.measuredAt.toString())
        return client.send("PUT", "/measurements/${measurement.id}", body) {}
    }

    override suspend fun deleteMeasurement(measurementId: Uuid): ApiResult<Unit> =
        client.send("DELETE", "/measurements/$measurementId") {}
}
