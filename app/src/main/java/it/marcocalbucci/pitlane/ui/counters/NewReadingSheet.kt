@file:OptIn(ExperimentalMaterial3Api::class)

package it.marcocalbucci.pitlane.ui.counters

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.SameDateChoice
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.components.GlassCancelButton
import it.marcocalbucci.pitlane.ui.components.GlassPrimaryButton
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.GlassTextField
import java.time.LocalDate

/**
 * Panel for a new manual reading: date (today by default), km, hours (only if the motorcycle uses
 * them) and a note. When the domain asks for a confirmation (lower value, readings already on that
 * date) the same panel switches to the confirmation step. It closes itself after a successful save.
 */
@Composable
fun NewReadingSheet(
    viewModel: ReadingFormViewModel,
    usesHours: Boolean,
    onDismissRequest: () -> Unit,
    motorcycleName: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onDismissRequest()
    }
    val confirmation = state.confirmation
    BottomSheetForm(
        title = stringResource(if (confirmation == null) R.string.reading_title else R.string.reading_confirm_title),
        onDismissRequest = onDismissRequest,
        subtitle = motorcycleName,
        actions = {
            if (confirmation == null) {
                GlassCancelButton(text = stringResource(R.string.action_cancel), onClick = onDismissRequest)
                GlassPrimaryButton(
                    text = stringResource(R.string.reading_save),
                    onClick = { viewModel.submit() },
                    enabled = !state.busy,
                    icon = Icons.Filled.Check,
                )
            } else {
                GlassCancelButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { viewModel.dismissConfirmation() },
                )
                GlassPrimaryButton(
                    text = stringResource(
                        if (confirmation.warnings.hasSameDate) {
                            R.string.reading_add
                        } else {
                            R.string.reading_save_anyway
                        },
                    ),
                    onClick = { viewModel.confirm(SameDateChoice.Add) },
                    enabled = !state.busy,
                    icon = Icons.Filled.Check,
                )
            }
        },
    ) {
        // Only the fields scroll: the actions below stay visible.
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (confirmation == null) {
                ReadingFormContent(
                    state = state,
                    usesHours = usesHours,
                    onKmChange = viewModel::onKmChange,
                    onHoursChange = viewModel::onHoursChange,
                    onNotesChange = viewModel::onNotesChange,
                    onDateChange = viewModel::onDateChange,
                )
            } else {
                ReadingConfirmationContent(
                    confirmation = confirmation,
                    usesHours = usesHours,
                    busy = state.busy,
                    onOverwrite = { viewModel.confirm(SameDateChoice.Overwrite) },
                )
            }
        }
    }
}

@Composable
private fun ReadingFormContent(
    state: ReadingFormState,
    usesHours: Boolean,
    onKmChange: (String) -> Unit,
    onHoursChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
) {
    var pickingDate by rememberSaveable { mutableStateOf(false) }

    // Read-only field with a transparent layer on top: a tap opens the date picker.
    Box(modifier = Modifier.fillMaxWidth()) {
        GlassTextField(
            value = OdometerFormat.formatDate(state.date),
            onValueChange = {},
            readOnly = true,
            label = stringResource(R.string.reading_field_date),
            trailingIcon = { Icon(imageVector = Icons.Filled.DateRange, contentDescription = null) },
            error = if (ReadingFormError.DateInFuture in state.errors) {
                stringResource(R.string.reading_error_date_future)
            } else {
                null
            },
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClickLabel = stringResource(R.string.reading_pick_date)) { pickingDate = true },
        )
    }

    val kmError = state.errors.firstOrNull {
        it == ReadingFormError.KmEmpty || it == ReadingFormError.KmInvalid || it == ReadingFormError.KmTooHigh
    }
    GlassTextField(
        value = state.km,
        onValueChange = onKmChange,
        label = stringResource(R.string.reading_field_km),
        suffix = stringResource(R.string.unit_km),
        error = kmError?.let { stringResource(kmErrorText(it)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )

    if (usesHours) {
        val hoursError = state.errors.firstOrNull {
            it == ReadingFormError.HoursInvalid || it == ReadingFormError.HoursTooHigh
        }
        GlassTextField(
            value = state.hours,
            onValueChange = onHoursChange,
            label = stringResource(R.string.reading_field_hours),
            suffix = stringResource(R.string.unit_hours),
            error = hoursError?.let { stringResource(hoursErrorText(it)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
    }

    GlassTextField(
        value = state.notes,
        onValueChange = onNotesChange,
        label = stringResource(R.string.reading_field_notes),
        singleLine = false,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )

    if (state.failed) {
        Text(
            text = stringResource(R.string.reading_save_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }

    if (pickingDate) {
        ReadingDatePickerDialog(
            selected = state.date,
            today = state.today,
            onConfirm = onDateChange,
            onDismiss = { pickingDate = false },
        )
    }
}

/** Date picker without future dates, shared with the closure of a maintenance. */
@Composable
internal fun ReadingDatePickerDialog(
    selected: LocalDate,
    today: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = OdometerFormat.dateToPickerMillis(selected),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                !OdometerFormat.pickerMillisToDate(utcTimeMillis).isAfter(today)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let { onConfirm(OdometerFormat.pickerMillisToDate(it)) }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

/**
 * Confirmation step. Readings already on that date: three-way choice (Aggiungi / Sovrascrivi /
 * Annulla), each with its own "lower value" note. Only a lower value: Annulla / Salva comunque.
 * "Sovrascrivi" is drawn here; the other two are the actions of the panel.
 */
@Composable
private fun ReadingConfirmationContent(
    confirmation: ReadingConfirmation,
    usesHours: Boolean,
    busy: Boolean,
    onOverwrite: () -> Unit,
) {
    val warnings = confirmation.warnings
    val locale = currentLocale()

    if (warnings.hasSameDate) {
        Text(
            text = stringResource(
                R.string.reading_same_date_message,
                OdometerFormat.formatDate(confirmation.input.readingDate),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                warnings.sameDate.forEach { reading ->
                    Text(
                        text = readingValuesText(reading, usesHours, locale),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }
        if (warnings.lowerOnAdd.any) {
            Text(
                text = stringResource(R.string.reading_lower_add, lowerFlagsText(warnings.lowerOnAdd)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (warnings.lowerOnOverwrite.any) {
            Text(
                text = stringResource(R.string.reading_lower_overwrite, lowerFlagsText(warnings.lowerOnOverwrite)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (busy) 0.38f else 1f),
            shape = RoundedCornerShape(16.dp),
            onClick = onOverwrite.takeIf { !busy },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.reading_overwrite),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    } else {
        Text(
            text = stringResource(R.string.reading_lower_only, lowerFlagsText(warnings.lowerOnAdd)),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun lowerFlagsText(flags: LowerFlags): String = stringResource(
    when {
        flags.km && flags.hours -> R.string.reading_flag_both
        flags.hours -> R.string.reading_flag_hours
        else -> R.string.reading_flag_km
    },
)

internal fun kmErrorText(error: ReadingFormError): Int = when (error) {
    ReadingFormError.KmTooHigh -> R.string.reading_error_km_too_high
    ReadingFormError.KmInvalid -> R.string.reading_error_km_invalid
    else -> R.string.reading_error_km_empty
}

internal fun hoursErrorText(error: ReadingFormError): Int = when (error) {
    ReadingFormError.HoursTooHigh -> R.string.reading_error_hours_too_high
    else -> R.string.reading_error_hours_invalid
}
