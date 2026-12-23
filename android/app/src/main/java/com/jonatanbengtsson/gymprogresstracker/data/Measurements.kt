package com.jonatanbengtsson.gymprogresstracker.data

import org.json.JSONObject
import java.math.BigDecimal
import java.time.Instant
import kotlin.uuid.Uuid

/** What a value is shown and typed in. It's stored as a whole number of a unit [decimals] powers of ten smaller. */
enum class MeasurementUnit(private val decimals: Int) {
    /** Stored in grams. */
    Kilograms(3),

    /** Stored in millimeters. */
    Centimeters(1);

    /** The stored [value] in this unit without trailing zeros, such as "62.5". */
    fun format(value: Int): String = BigDecimal(value).movePointLeft(decimals).stripTrailingZeros().toPlainString()

    /** The value to store for [text], which can have a decimal comma or point, or null if it isn't a number. */
    fun parse(text: String): Int? = text.replace(',', '.').toBigDecimalOrNull()?.movePointRight(decimals)?.toInt()
}

/** What can be measured, in the order they're shown. [key] is the name the API and the app's database have for it. */
enum class MeasurementType(val key: String, val unit: MeasurementUnit) {
    Weight("weight_grams", MeasurementUnit.Kilograms),
    Shoulders("shoulders_millimeters", MeasurementUnit.Centimeters),
    Chest("chest_millimeters", MeasurementUnit.Centimeters),
    Waist("waist_millimeters", MeasurementUnit.Centimeters),
    Hips("hips_millimeters", MeasurementUnit.Centimeters),
    LeftArm("left_arm_millimeters", MeasurementUnit.Centimeters),
    RightArm("right_arm_millimeters", MeasurementUnit.Centimeters),
    LeftForearm("left_forearm_millimeters", MeasurementUnit.Centimeters),
    RightForearm("right_forearm_millimeters", MeasurementUnit.Centimeters),
    LeftThigh("left_thigh_millimeters", MeasurementUnit.Centimeters),
    RightThigh("right_thigh_millimeters", MeasurementUnit.Centimeters),
    LeftCalf("left_calf_millimeters", MeasurementUnit.Centimeters),
    RightCalf("right_calf_millimeters", MeasurementUnit.Centimeters)
}

/** What the user measured at one time. [values] are in grams or millimeters depending on the type, without those not measured. */
data class Measurement(val id: Uuid, val measuredAt: Instant, val values: Map<MeasurementType, Int>)

/** The values by the [MeasurementType.key] of their type. */
fun Map<MeasurementType, Int>.toJson(): JSONObject =
    entries.fold(JSONObject()) { json, (type, value) -> json.put(type.key, value) }

/** The values in the object, by the [MeasurementType.key] of their type. Anything else in it is ignored. */
fun JSONObject.toMeasurementValues(): Map<MeasurementType, Int> =
    MeasurementType.entries.filter { has(it.key) }.associateWith { getInt(it.key) }
