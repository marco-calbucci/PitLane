package it.marcocalbucci.pitlane.ui.maintenance

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/**
 * "Nuova manutenzione" panel. Closes itself when the maintenance is saved. Validation messages
 * come from the domain codes; the form only parses the text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceFormSheet(
    viewModel: MaintenanceFormViewModel,
    usesHours: Boolean,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onDismissRequest()
    }

    BottomSheetForm(
        title = stringResource(R.string.maintenance_form_title),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(onClick = viewModel::submit, enabled = !state.busy) {
                Text(stringResource(R.string.maintenance_save))
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = { value -> viewModel.edit { it.copy(title = value) } },
                label = { Text(stringResource(R.string.maintenance_field_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.notes,
                onValueChange = { value -> viewModel.edit { it.copy(notes = value) } },
                label = { Text(stringResource(R.string.maintenance_field_notes)) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            SwitchRow(
                labelRes = R.string.maintenance_periodic,
                checked = state.periodic,
                onCheckedChange = { on -> viewModel.edit { it.copy(periodic = on) } },
            )
            if (state.periodic) {
                SwitchRow(
                    labelRes = R.string.maintenance_ask_keep,
                    checked = state.askKeepPeriodicity,
                    onCheckedChange = { on -> viewModel.edit { it.copy(askKeepPeriodicity = on) } },
                )
            }

            Text(
                text = stringResource(R.string.maintenance_section_dues),
                style = MaterialTheme.typography.titleSmall,
            )

            DueBlock(
                titleRes = R.string.maintenance_due_date,
                enabled = state.date.enabled,
                onEnabledChange = { on -> viewModel.edit { it.copy(date = it.date.copy(enabled = on)) } },
            ) {
                NumberField(
                    label = stringResource(R.string.maintenance_target_date),
                    value = state.date.target,
                    onValueChange = { value -> viewModel.edit { it.copy(date = it.date.copy(target = value)) } },
                    keyboardType = KeyboardType.Text,
                )
                NumberField(
                    label = stringResource(R.string.maintenance_warning_days),
                    value = state.date.warning,
                    onValueChange = { value -> viewModel.edit { it.copy(date = it.date.copy(warning = value)) } },
                )
                if (state.periodic) {
                    NumberField(
                        label = stringResource(R.string.maintenance_interval_date),
                        value = state.date.interval,
                        onValueChange = { value -> viewModel.edit { it.copy(date = it.date.copy(interval = value)) } },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IntervalDateUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = state.dateIntervalUnit == unit,
                                onClick = { viewModel.edit { it.copy(dateIntervalUnit = unit) } },
                                label = { Text(stringResource(unit.labelRes())) },
                            )
                        }
                    }
                }
            }

            DueBlock(
                titleRes = R.string.maintenance_due_km,
                enabled = state.km.enabled,
                onEnabledChange = { on -> viewModel.edit { it.copy(km = it.km.copy(enabled = on)) } },
            ) {
                NumberField(
                    label = stringResource(R.string.maintenance_target_km),
                    value = state.km.target,
                    onValueChange = { value -> viewModel.edit { it.copy(km = it.km.copy(target = value)) } },
                )
                NumberField(
                    label = stringResource(R.string.maintenance_warning_km),
                    value = state.km.warning,
                    onValueChange = { value -> viewModel.edit { it.copy(km = it.km.copy(warning = value)) } },
                )
                if (state.periodic) {
                    NumberField(
                        label = stringResource(R.string.maintenance_interval_km),
                        value = state.km.interval,
                        onValueChange = { value -> viewModel.edit { it.copy(km = it.km.copy(interval = value)) } },
                    )
                }
            }

            if (usesHours) {
                DueBlock(
                    titleRes = R.string.maintenance_due_hours,
                    enabled = state.hours.enabled,
                    onEnabledChange = { on -> viewModel.edit { it.copy(hours = it.hours.copy(enabled = on)) } },
                ) {
                    NumberField(
                        label = stringResource(R.string.maintenance_target_hours),
                        value = state.hours.target,
                        onValueChange = { value -> viewModel.edit { it.copy(hours = it.hours.copy(target = value)) } },
                        keyboardType = KeyboardType.Decimal,
                    )
                    NumberField(
                        label = stringResource(R.string.maintenance_warning_hours),
                        value = state.hours.warning,
                        onValueChange = { value -> viewModel.edit { it.copy(hours = it.hours.copy(warning = value)) } },
                        keyboardType = KeyboardType.Decimal,
                    )
                    if (state.periodic) {
                        NumberField(
                            label = stringResource(R.string.maintenance_interval_hours),
                            value = state.hours.interval,
                            onValueChange = { value ->
                                viewModel.edit { it.copy(hours = it.hours.copy(interval = value)) }
                            },
                            keyboardType = KeyboardType.Decimal,
                        )
                    }
                }
            }

            state.errors.map { it.code }.distinct().forEach { code ->
                Text(
                    text = stringResource(errorRes(code)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.failed) {
                Text(
                    text = stringResource(R.string.maintenance_save_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    @StringRes labelRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** One deadline block: a switch for the unit, and its fields when it is on. */
@Composable
private fun DueBlock(
    @StringRes titleRes: Int,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchRow(labelRes = titleRes, checked = enabled, onCheckedChange = onEnabledChange)
        if (enabled) {
            Column(
                modifier = Modifier.padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Number,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

@StringRes
private fun IntervalDateUnit.labelRes(): Int = when (this) {
    IntervalDateUnit.Days -> R.string.maintenance_unit_days
    IntervalDateUnit.Months -> R.string.maintenance_unit_months
    IntervalDateUnit.Years -> R.string.maintenance_unit_years
}

@StringRes
private fun errorRes(code: MaintenanceErrorCode): Int = when (code) {
    MaintenanceErrorCode.TitleEmpty -> R.string.maintenance_error_title_empty
    MaintenanceErrorCode.TitleTooLong -> R.string.maintenance_error_title_too_long
    MaintenanceErrorCode.NoDue -> R.string.maintenance_error_no_due
    MaintenanceErrorCode.DuplicateUnit -> R.string.maintenance_error_duplicate_unit
    MaintenanceErrorCode.HoursNotAllowed -> R.string.maintenance_error_hours_not_allowed
    MaintenanceErrorCode.MissingTarget -> R.string.maintenance_error_missing_target
    MaintenanceErrorCode.UnexpectedTarget -> R.string.maintenance_error_unexpected_target
    MaintenanceErrorCode.TargetOutOfRange -> R.string.maintenance_error_target_out_of_range
    MaintenanceErrorCode.WarningNegative -> R.string.maintenance_error_warning_negative
    MaintenanceErrorCode.WarningTooHigh -> R.string.maintenance_error_warning_too_high
    MaintenanceErrorCode.IntervalNotPositive -> R.string.maintenance_error_interval_not_positive
    MaintenanceErrorCode.IntervalTooHigh -> R.string.maintenance_error_interval_too_high
    MaintenanceErrorCode.MissingIntervalDateUnit -> R.string.maintenance_error_missing_interval_unit
    MaintenanceErrorCode.NoInterval -> R.string.maintenance_error_no_interval
}
