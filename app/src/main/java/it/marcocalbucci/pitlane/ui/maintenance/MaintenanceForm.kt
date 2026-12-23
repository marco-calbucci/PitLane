package it.marcocalbucci.pitlane.ui.maintenance

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode
import it.marcocalbucci.pitlane.ui.components.GlassSwitch
import it.marcocalbucci.pitlane.ui.components.GlassTextField
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

/**
 * Fields of the maintenance form, without the container: used by the sheet for both creation and
 * edit. Each domain error is shown on its own field or unit block ([MaintenanceFormErrors]); the
 * form only parses the text.
 */
@Composable
fun MaintenanceForm(
    state: MaintenanceFormState,
    usesHours: Boolean,
    onEdit: ((MaintenanceFormState) -> MaintenanceFormState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val errors = state.errors
    fun message(field: FormField, unit: DueUnit? = null): Int? =
        MaintenanceFormErrors.find(errors, field, unit)?.let { errorRes(it, unit) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextInput(
            label = stringResource(R.string.maintenance_field_title),
            value = state.title,
            onValueChange = { value -> onEdit { it.copy(title = value) } },
            placeholder = stringResource(R.string.maintenance_title_placeholder),
            errorRes = message(FormField.Title),
        )
        TextInput(
            label = stringResource(R.string.maintenance_field_notes),
            value = state.notes,
            onValueChange = { value -> onEdit { it.copy(notes = value) } },
            singleLine = false,
        )

        SwitchRow(
            labelRes = R.string.maintenance_periodic,
            icon = Icons.Filled.Refresh,
            checked = state.periodic,
            onCheckedChange = { on -> onEdit { it.copy(periodic = on) } },
        )
        if (state.periodic) {
            SwitchRow(
                labelRes = R.string.maintenance_ask_keep,
                icon = Icons.Filled.Schedule,
                checked = state.askKeepPeriodicity,
                onCheckedChange = { on -> onEdit { it.copy(askKeepPeriodicity = on) } },
            )
        }
        ErrorLine(message(FormField.Periodic))

        Text(
            text = stringResource(R.string.maintenance_section_dues).uppercase(),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 12.dp),
        )
        ErrorLine(message(FormField.Dues))

        DueBlock(
            titleRes = R.string.maintenance_due_date,
            icon = Icons.Filled.DateRange,
            enabled = state.date.enabled,
            onEnabledChange = { on -> onEdit { it.copy(date = it.date.copy(enabled = on)) } },
            unitErrorRes = message(FormField.Unit, DueUnit.Date),
        ) {
            MaintenanceDateField(
                label = stringResource(R.string.maintenance_target_date),
                value = state.date.target,
                onDatePicked = { value ->
                    onEdit { it.copy(date = it.date.copy(target = value, targetTouched = true)) }
                },
                errorRes = message(FormField.Target, DueUnit.Date),
            )
            NumberField(
                label = stringResource(R.string.maintenance_warning_days),
                value = state.date.warning,
                onValueChange = { value -> onEdit { it.copy(date = it.date.copy(warning = value)) } },
                errorRes = message(FormField.Warning, DueUnit.Date),
            )
            if (state.periodic) {
                NumberField(
                    label = stringResource(R.string.maintenance_interval_date),
                    value = state.date.interval,
                    onValueChange = { value -> onEdit { it.copy(date = it.date.copy(interval = value)) } },
                    errorRes = message(FormField.Interval, DueUnit.Date),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntervalDateUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = state.dateIntervalUnit == unit,
                            onClick = { onEdit { it.copy(dateIntervalUnit = unit) } },
                            label = { Text(stringResource(unit.labelRes()), maxLines = 1, softWrap = false) },
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }
        }

        DueBlock(
            titleRes = R.string.maintenance_due_km,
            icon = Icons.Filled.Speed,
            enabled = state.km.enabled,
            onEnabledChange = { on -> onEdit { it.copy(km = it.km.copy(enabled = on)) } },
            unitErrorRes = message(FormField.Unit, DueUnit.Km),
        ) {
            NumberField(
                label = stringResource(R.string.maintenance_target_km),
                value = state.km.target,
                onValueChange = { value ->
                    onEdit { it.copy(km = it.km.copy(target = value, targetTouched = value.isNotBlank())) }
                },
                errorRes = message(FormField.Target, DueUnit.Km),
            )
            NumberField(
                label = stringResource(R.string.maintenance_warning_km),
                value = state.km.warning,
                onValueChange = { value -> onEdit { it.copy(km = it.km.copy(warning = value)) } },
                errorRes = message(FormField.Warning, DueUnit.Km),
            )
            if (state.periodic) {
                NumberField(
                    label = stringResource(R.string.maintenance_interval_km),
                    value = state.km.interval,
                    onValueChange = { value -> onEdit { it.copy(km = it.km.copy(interval = value)) } },
                    errorRes = message(FormField.Interval, DueUnit.Km),
                )
            }
        }

        if (usesHours) {
            DueBlock(
                titleRes = R.string.maintenance_due_hours,
                icon = Icons.Filled.Schedule,
                enabled = state.hours.enabled,
                onEnabledChange = { on -> onEdit { it.copy(hours = it.hours.copy(enabled = on)) } },
                unitErrorRes = message(FormField.Unit, DueUnit.Hours),
            ) {
                NumberField(
                    label = stringResource(R.string.maintenance_target_hours),
                    value = state.hours.target,
                    onValueChange = { value ->
                        onEdit { it.copy(hours = it.hours.copy(target = value, targetTouched = value.isNotBlank())) }
                    },
                    keyboardType = KeyboardType.Decimal,
                    errorRes = message(FormField.Target, DueUnit.Hours),
                )
                NumberField(
                    label = stringResource(R.string.maintenance_warning_hours),
                    value = state.hours.warning,
                    onValueChange = { value -> onEdit { it.copy(hours = it.hours.copy(warning = value)) } },
                    keyboardType = KeyboardType.Decimal,
                    errorRes = message(FormField.Warning, DueUnit.Hours),
                )
                if (state.periodic) {
                    NumberField(
                        label = stringResource(R.string.maintenance_interval_hours),
                        value = state.hours.interval,
                        onValueChange = { value -> onEdit { it.copy(hours = it.hours.copy(interval = value)) } },
                        keyboardType = KeyboardType.Decimal,
                        errorRes = message(FormField.Interval, DueUnit.Hours),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorLine(@StringRes errorRes: Int?) {
    if (errorRes == null) return
    Text(
        text = stringResource(errorRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

/** A whole row that toggles (not only the switch), with a small icon tile before the label. */
@Composable
private fun SwitchRow(
    @StringRes labelRes: Int,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(it)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .border(1.dp, PitlaneTheme.glass.divider, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f),
        )
        // The row handles the click: the switch is only the visual.
        GlassSwitch(checked = checked)
    }
}

/** One deadline block: a switch for the unit, its unit-level error, and its fields when it is on. */
@Composable
private fun DueBlock(
    @StringRes titleRes: Int,
    icon: ImageVector,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    @StringRes unitErrorRes: Int?,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchRow(labelRes = titleRes, icon = icon, checked = enabled, onCheckedChange = onEnabledChange)
        ErrorLine(unitErrorRes)
        if (enabled) {
            val line = PitlaneTheme.glass.divider
            Column(
                modifier = Modifier
                    .padding(start = 16.dp)
                    .drawBehind {
                        val width = 2.dp.toPx()
                        drawLine(
                            color = line,
                            start = Offset(width / 2, 0f),
                            end = Offset(width / 2, size.height),
                            strokeWidth = width,
                        )
                    }
                    .padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun TextInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes errorRes: Int? = null,
    singleLine: Boolean = true,
    placeholder: String? = null,
) {
    GlassTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        placeholder = placeholder,
        error = errorRes?.let { stringResource(it) },
        singleLine = singleLine,
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Number,
    @StringRes errorRes: Int? = null,
) {
    GlassTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        error = errorRes?.let { stringResource(it) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

@StringRes
private fun IntervalDateUnit.labelRes(): Int = when (this) {
    IntervalDateUnit.Days -> R.string.maintenance_unit_days
    IntervalDateUnit.Months -> R.string.maintenance_unit_months
    IntervalDateUnit.Years -> R.string.maintenance_unit_years
}

/** The date has its own wording: a bad date is "Data non valida", not a generic value. */
@StringRes
private fun errorRes(code: MaintenanceErrorCode, unit: DueUnit?): Int = when {
    unit == DueUnit.Date && code == MaintenanceErrorCode.TargetOutOfRange -> R.string.maintenance_error_date_invalid
    unit == DueUnit.Date && code == MaintenanceErrorCode.MissingTarget -> R.string.maintenance_error_date_missing
    else -> when (code) {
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
}
