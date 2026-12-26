package com.jonatanbengtsson.liftnotes.ui.measurements

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jonatanbengtsson.liftnotes.R
import com.jonatanbengtsson.liftnotes.data.MeasurementType
import com.jonatanbengtsson.liftnotes.data.MeasurementUnit

@get:StringRes
internal val MeasurementType.label: Int
    get() = when (this) {
        MeasurementType.Weight -> R.string.measurement_weight
        MeasurementType.Shoulders -> R.string.measurement_shoulders
        MeasurementType.Chest -> R.string.measurement_chest
        MeasurementType.Waist -> R.string.measurement_waist
        MeasurementType.Hips -> R.string.measurement_hips
        MeasurementType.LeftArm -> R.string.measurement_left_arm
        MeasurementType.RightArm -> R.string.measurement_right_arm
        MeasurementType.LeftForearm -> R.string.measurement_left_forearm
        MeasurementType.RightForearm -> R.string.measurement_right_forearm
        MeasurementType.LeftThigh -> R.string.measurement_left_thigh
        MeasurementType.RightThigh -> R.string.measurement_right_thigh
        MeasurementType.LeftCalf -> R.string.measurement_left_calf
        MeasurementType.RightCalf -> R.string.measurement_right_calf
    }

@get:StringRes
internal val MeasurementUnit.label: Int
    get() = when (this) {
        MeasurementUnit.Kilograms -> R.string.unit_kilograms
        MeasurementUnit.Centimeters -> R.string.unit_centimeters
    }

/** The stored [value] of the type with its unit, such as "82.5 kg". */
@Composable
internal fun MeasurementType.format(value: Int): String =
    stringResource(R.string.measurement_value, unit.format(value), stringResource(unit.label))
