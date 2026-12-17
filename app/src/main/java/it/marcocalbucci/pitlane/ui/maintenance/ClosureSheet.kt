package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.usecase.ClosurePreview
import it.marcocalbucci.pitlane.domain.usecase.CounterProposal
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.ReadingDatePickerDialog
import it.marcocalbucci.pitlane.ui.counters.ReadingFormError
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.counters.hoursErrorText
import it.marcocalbucci.pitlane.ui.counters.kmErrorText
import java.util.Locale

/**
 * Closure of a maintenance: data (date, km, hours), then confirmation with the next deadlines, the
 * warnings, the counter proposal and "Crea lavoro", which adds a third step with the work form.
 * [onClosed] is called once the closure is written.
 */
@Composable
fun ClosureSheet(
    viewModel: ClosureViewModel,
    usesHours: Boolean,
    onDismissRequest: () -> Unit,
    onClosed: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.closed) {
        if (state.closed) onClosed()
    }
    val preview = state.preview
    val blocked = state.blocked
    val onForm = !state.loading && blocked == null && preview == null

    BottomSheetForm(
        title = stringResource(
            when (state.step) {
                ClosureStep.Data -> R.string.closure_title
                ClosureStep.Confirm -> R.string.closure_confirm_title
                ClosureStep.Work -> R.string.closure_work_title
            },
        ),
        onDismissRequest = onDismissRequest,
        actions = {
            // The other steps have their own buttons.
            if (preview == null) {
                TextButton(onClick = onDismissRequest, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_cancel))
                }
                if (onForm) {
                    Button(
                        onClick = viewModel::proceed,
                        enabled = !state.busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.closure_next)) }
                }
            }
        },
    ) {
        when {
            blocked != null -> Text(
                text = stringResource(
                    when (blocked) {
                        ClosureBlock.NotOpen -> R.string.closure_not_open
                        ClosureBlock.NotFound -> R.string.maintenance_edit_not_found
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )

            state.loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            state.step == ClosureStep.Work -> ClosureWorkStep(
                state = state,
                usesHours = usesHours,
                viewModel = viewModel,
                modifier = Modifier.weight(1f, fill = false),
            )

            else -> {
                // The content scrolls, the buttons below stay visible.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (preview == null) {
                        ClosureFields(
                            state = state,
                            usesHours = usesHours,
                            onDateChange = viewModel::onDateChange,
                            onKmChange = viewModel::onKmChange,
                            onHoursChange = viewModel::onHoursChange,
                        )
                    } else {
                        ClosureSummary(
                            state = state,
                            preview = preview,
                            usesHours = usesHours,
                            onUpdateCounterChange = viewModel::onUpdateCounterChange,
                        )
                        CreateWorkSwitch(
                            checked = state.createWork,
                            enabled = state.canAct,
                            onCheckedChange = viewModel::onCreateWorkChange,
                        )
                    }
                    if (state.failed) {
                        Text(
                            text = stringResource(R.string.closure_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                val closureCase = state.closureCase
                if (closureCase != null) {
                    ClosureButtons(
                        closureCase = closureCase,
                        usesHours = usesHours,
                        createWork = state.createWork,
                        enabled = state.canAct,
                        onConfirm = viewModel::confirm,
                        onBack = viewModel::back,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClosureFields(
    state: ClosureFormState,
    usesHours: Boolean,
    onDateChange: (java.time.LocalDate) -> Unit,
    onKmChange: (String) -> Unit,
    onHoursChange: (String) -> Unit,
) {
    val form = state.form
    var pickingDate by rememberSaveable { mutableStateOf(false) }

    // Read-only field with a transparent layer on top: a tap opens the date picker.
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = OdometerFormat.formatDate(form.date),
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.closure_field_date)) },
            trailingIcon = { Icon(imageVector = Icons.Filled.DateRange, contentDescription = null) },
            isError = ReadingFormError.DateInFuture in form.errors,
            supportingText = if (ReadingFormError.DateInFuture in form.errors) {
                { Text(stringResource(R.string.reading_error_date_future)) }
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

    val kmError = form.errors.firstOrNull {
        it == ReadingFormError.KmEmpty || it == ReadingFormError.KmInvalid || it == ReadingFormError.KmTooHigh
    }
    OutlinedTextField(
        value = form.km,
        onValueChange = onKmChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.reading_field_km)) },
        suffix = { Text(stringResource(R.string.unit_km)) },
        singleLine = true,
        isError = kmError != null,
        supportingText = if (kmError != null) {
            { Text(stringResource(kmErrorText(kmError))) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = if (usesHours) ImeAction.Next else ImeAction.Done,
        ),
    )

    if (usesHours) {
        val hoursError = form.errors.firstOrNull {
            it == ReadingFormError.HoursInvalid || it == ReadingFormError.HoursTooHigh
        }
        OutlinedTextField(
            value = form.hours,
            onValueChange = onHoursChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.reading_field_hours)) },
            suffix = { Text(stringResource(R.string.unit_hours)) },
            singleLine = true,
            isError = hoursError != null,
            supportingText = if (hoursError != null) {
                { Text(stringResource(hoursErrorText(hoursError))) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        )
    }

    if (pickingDate) {
        ReadingDatePickerDialog(
            selected = form.date,
            today = form.today,
            onConfirm = onDateChange,
            onDismiss = { pickingDate = false },
        )
    }
}

@Composable
private fun ClosureSummary(
    state: ClosureFormState,
    preview: ClosurePreview,
    usesHours: Boolean,
    onUpdateCounterChange: (Boolean) -> Unit,
) {
    val locale = currentLocale()
    val closureCase = closureCaseOf(preview)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = preview.entry.maintenance.title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.closure_summary_date, OdometerFormat.formatDate(preview.values.readingDate)),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = valuesText(preview.values.kmM, preview.values.hoursS, locale),
            style = MaterialTheme.typography.bodyLarge,
        )
    }

    if (closureCase == ClosureCase.Ask || closureCase == ClosureCase.Automatic) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(
                    if (closureCase == ClosureCase.Ask) R.string.closure_next_if_kept else R.string.closure_next_auto,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            preview.next?.dues.orEmpty().forEach { due ->
                Text(text = nextDueText(due, locale), style = MaterialTheme.typography.bodyLarge)
            }
        }
        // Shown also when the motorcycle no longer uses hours and the row is hidden elsewhere.
        if (state.losesHoursRepetition) {
            WarningBanner(
                message = stringResource(
                    when {
                        usesHours && closureCase == ClosureCase.Ask -> R.string.closure_lost_hours_missing_ask
                        usesHours -> R.string.closure_lost_hours_missing_auto
                        closureCase == ClosureCase.Ask -> R.string.closure_lost_hours_unused_ask
                        else -> R.string.closure_lost_hours_unused_auto
                    },
                ),
            )
        }
    }

    if (closureCase == ClosureCase.NoNextDue) {
        WarningBanner(
            message = stringResource(
                if (usesHours) R.string.closure_no_next_missing else R.string.closure_no_next_unused,
            ),
        )
    }

    preview.counterProposal?.let { proposal ->
        CounterSwitch(
            proposal = proposal,
            checked = state.updateCounter,
            enabled = !state.busy && !state.closed,
            locale = locale,
            onCheckedChange = onUpdateCounterChange,
        )
    }
}

@Composable
private fun CounterSwitch(
    proposal: CounterProposal,
    checked: Boolean,
    enabled: Boolean,
    locale: Locale,
    onCheckedChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.closure_update_counter), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = valuesText(proposal.input.kmM, proposal.input.hoursS, locale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        if (proposal.lower.any) {
            Text(
                text = stringResource(
                    R.string.closure_counter_lower,
                    stringResource(
                        when {
                            proposal.lower.km && proposal.lower.hours -> R.string.reading_flag_both
                            proposal.lower.hours -> R.string.reading_flag_hours
                            else -> R.string.reading_flag_km
                        },
                    ),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** "Crea lavoro": off at every opening of the panel. */
@Composable
private fun CreateWorkSwitch(checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.closure_create_work),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ClosureButtons(
    closureCase: ClosureCase,
    usesHours: Boolean,
    createWork: Boolean,
    enabled: Boolean,
    onConfirm: (Boolean?) -> Unit,
    onBack: () -> Unit,
) {
    val buttonModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (closureCase) {
            ClosureCase.NotPeriodic, ClosureCase.Automatic ->
                Button(onClick = { onConfirm(null) }, enabled = enabled, modifier = buttonModifier) {
                    Text(
                        stringResource(
                            if (createWork) R.string.closure_continue else R.string.maintenance_action_close,
                        ),
                    )
                }

            ClosureCase.Ask -> {
                Button(onClick = { onConfirm(true) }, enabled = enabled, modifier = buttonModifier) {
                    Text(stringResource(if (createWork) R.string.closure_keep_continue else R.string.closure_keep))
                }
                OutlinedButton(onClick = { onConfirm(false) }, enabled = enabled, modifier = buttonModifier) {
                    Text(
                        stringResource(if (createWork) R.string.closure_suspend_continue else R.string.closure_suspend),
                    )
                }
            }

            ClosureCase.NoNextDue ->
                Button(onClick = { onConfirm(false) }, enabled = enabled, modifier = buttonModifier) {
                    Text(
                        stringResource(if (createWork) R.string.closure_suspend_continue else R.string.closure_suspend),
                    )
                }
        }
        TextButton(
            onClick = onBack,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                stringResource(
                    if (closureCase == ClosureCase.NoNextDue && usesHours) {
                        R.string.closure_back_add_hours
                    } else {
                        R.string.closure_back
                    },
                ),
            )
        }
    }
}

/** "12.430 km" or "12.430 km · 214,5 h". */
@Composable
private fun valuesText(kmM: Long, hoursS: Long?, locale: Locale): String {
    val km = stringResource(R.string.value_km, OdometerFormat.formatKm(kmM, locale))
    val hours = hoursS?.let { stringResource(R.string.value_hours, OdometerFormat.formatHours(it, locale)) }
    return listOfNotNull(km, hours).joinToString(" · ")
}

/** A deadline that would be created. Shared with the reactivation panel. */
@Composable
internal fun nextDueText(due: DueInput, locale: Locale): String = when (due.unit) {
    DueUnit.Date -> stringResource(
        R.string.maintenance_detail_target_date,
        due.targetDate?.let(OdometerFormat::formatDate).orEmpty(),
    )
    DueUnit.Km -> stringResource(
        R.string.maintenance_detail_target_km,
        due.targetAmount?.let { OdometerFormat.formatKm(it, locale) }.orEmpty(),
    )
    DueUnit.Hours -> stringResource(
        R.string.maintenance_detail_target_hours,
        due.targetAmount?.let { OdometerFormat.formatHours(it, locale) }.orEmpty(),
    )
}
