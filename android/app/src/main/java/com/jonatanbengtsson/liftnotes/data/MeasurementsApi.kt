package com.jonatanbengtsson.liftnotes.data

import org.json.JSONObject
import java.time.Instant
import kotlin.uuid.Uuid

interface MeasurementsApi {
    /** Lists the user's measurements, newest first. */
    suspend fun getMeasurements(): ApiResult<List<Measurement>>

    /**
     * Lists the measurements of the users [userIds], newest first: at most [limit], leaving out those
     * from after [until], if they aren't null. [ApiResult.Rejected] with 403 if one of the users isn't a
     * friend.
     */
    suspend fun getMeasurementsOf(
        userIds: Collection<Int>,
        until: Instant? = null,
        limit: Int? = null
    ): ApiResult<List<LoggedBy<Measurement>>>

    /**
     * Makes the user's measurement with the id of [measurement] match it, creating it if it doesn't exist
     * yet, so sending the same measurement again changes nothing.
     */
    suspend fun putMeasurement(measurement: Measurement): ApiResult<Unit>

    /** Deletes the user's measurement [measurementId], if there is one. */
    suspend fun deleteMeasurement(measurementId: Uuid): ApiResult<Unit>
}

class HttpMeasurementsApi(private val client: ApiClient) : MeasurementsApi {

    override suspend fun getMeasurements(): ApiResult<List<Measurement>> =
        client.getOwn({ userId -> "/measurements" + userListQuery(listOf(userId)) }) { json ->
            json.getJSONArray("measurements").objects().map(::parseMeasurement)
        }

    override suspend fun getMeasurementsOf(
        userIds: Collection<Int>,
        until: Instant?,
        limit: Int?
    ): ApiResult<List<LoggedBy<Measurement>>> = client.send("GET", "/measurements" + userListQuery(userIds, until, limit)) { json ->
        json.getJSONArray("measurements").objects().map { it.toLoggedBy(::parseMeasurement) }
    }

    override suspend fun putMeasurement(measurement: Measurement): ApiResult<Unit> {
        val body = measurement.values.toJson().put("measured_at", measurement.measuredAt.toString())
        return client.send("PUT", "/measurements/${measurement.id}", body) {}
    }

    override suspend fun deleteMeasurement(measurementId: Uuid): ApiResult<Unit> =
        client.send("DELETE", "/measurements/$measurementId") {}
}

private fun parseMeasurement(json: JSONObject) = Measurement(
    id = Uuid.parse(json.getString("measurement_id")),
    measuredAt = parseTimestamp(json.getString("measured_at")),
    values = json.toMeasurementValues()
)
