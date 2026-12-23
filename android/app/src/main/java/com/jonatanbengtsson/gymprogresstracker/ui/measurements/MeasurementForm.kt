package com.jonatanbengtsson.gymprogresstracker.ui.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.data.MeasurementType
import com.jonatanbengtsson.gymprogresstracker.ui.theme.GymProgressTrackerTheme

/** Weight has a row to itself, and the others share one two by two, so the left and right side of a body part meet. */
private val FIELD_ROWS: List<List<MeasurementType>> =
    listOf(listOf(MeasurementType.Weight)) + (MeasurementType.entries - MeasurementType.Weight).chunked(2)

/** A field for everything that can be measured above a button with [saveText], which stays visible while the fields scroll. */
@Composable
internal fun MeasurementForm(
    uiState: EditMeasurementUiState,
    saveText: String,
    onInputChange: (MeasurementType, String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, top = 16.dp, end = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FIELD_ROWS.forEach { types ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    types.forEach { type ->
                        MeasurementField(
                            type = type,
                            text = uiState.inputs[type].orEmpty(),
                            isError = uiState.isInvalid(type),
                            isLast = type == MeasurementType.entries.last(),
                            onTextChange = { onInputChange(type, it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Button(
            onClick = onSave,
            enabled = uiState.canSave,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(saveText)
        }
    }
}

@Composable
private fun MeasurementField(
    type: MeasurementType,
    text: String,
    isError: Boolean,
    isLast: Boolean,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        modifier = modifier,
        label = { Text(stringResource(type.label)) },
        suffix = { Text(stringResource(type.unit.label)) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = if (isLast) ImeAction.Done else ImeAction.Next
        )
    )
}

@Preview(showBackground = true)
@Composable
fun MeasurementFormPreview() {
    GymProgressTrackerTheme {
        MeasurementForm(
            uiState = EditMeasurementUiState(
                inputs = mapOf(MeasurementType.Weight to "82,5", MeasurementType.LeftArm to "38.5", MeasurementType.RightArm to "0")
            ),
            saveText = "Save",
            onInputChange = { _, _ -> },
            onSave = {}
        )
    }
}
