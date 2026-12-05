@file:OptIn(ExperimentalMaterial3Api::class)

package it.marcocalbucci.pitlane.ui.maintenance

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat

/**
 * Deadline date of the maintenance form: a read-only field that opens the Material 3 date picker.
 * Past and future dates are allowed. The value stays a GG-MM-AAAA text, as the mapper expects.
 * A picked date cannot be emptied: to remove it, switch off the date block.
 */
@Composable
internal fun MaintenanceDateField(
    label: String,
    value: String,
    onDatePicked: (String) -> Unit,
    @StringRes errorRes: Int? = null,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val error = errorRes?.let { stringResource(it) }

    // Read-only field with a transparent layer on top: a tap opens the date picker.
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            singleLine = true,
            trailingIcon = { Icon(imageVector = Icons.Filled.DateRange, contentDescription = null) },
            isError = error != null,
            supportingText = if (error != null) ({ Text(error) }) else null,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClickLabel = stringResource(R.string.reading_pick_date)) { picking = true },
        )
    }

    if (picking) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = pickerInitialMillis(value, DatePickerDefaults.YearRange),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onDatePicked(OdometerFormat.formatDate(OdometerFormat.pickerMillisToDate(it)))
                        }
                        picking = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/**
 * Initial selection of the picker for the text of the field: null if blank, not a date, or outside
 * the [years] of the picker (which would not accept it).
 */
internal fun pickerInitialMillis(text: String, years: IntRange): Long? {
    val date = MaintenanceFormMapper.parseDate(text) ?: return null
    if (date.year !in years) return null
    return OdometerFormat.dateToPickerMillis(date)
}
