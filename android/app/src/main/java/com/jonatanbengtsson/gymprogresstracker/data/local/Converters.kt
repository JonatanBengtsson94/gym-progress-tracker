package com.jonatanbengtsson.gymprogresstracker.data.local

import androidx.room.TypeConverter
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.data.toJson
import com.jonatanbengtsson.gymprogresstracker.data.toMeasurementValues
import org.json.JSONObject
import java.time.Instant
import kotlin.uuid.Uuid

class Converters {
    @TypeConverter
    fun uuidToString(uuid: Uuid): String = uuid.toString()

    @TypeConverter
    fun stringToUuid(value: String): Uuid = Uuid.parse(value)

    @TypeConverter
    fun instantToEpochMillis(instant: Instant): Long = instant.toEpochMilli()

    @TypeConverter
    fun epochMillisToInstant(millis: Long): Instant = Instant.ofEpochMilli(millis)

    @TypeConverter
    fun measurementValuesToJson(values: Map<MeasurementType, Int>): String = values.toJson().toString()

    @TypeConverter
    fun jsonToMeasurementValues(json: String): Map<MeasurementType, Int> = JSONObject(json).toMeasurementValues()
}
