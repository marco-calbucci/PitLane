@file:OptIn(ExperimentalMaterial3Api::class)

package it.marcocalbucci.pitlane.ui.works

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import it.marcocalbucci.pitlane.domain.rules.WorkValidator
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import java.time.LocalDate
import java.util.Locale

/**
 * New work in the current folder, or edit of an existing one ([isEdit]). Step 2 appears only for a
 * new work, when the domain proposes a new reading for the counter. It closes itself once saved.
 */
@Composable
fun WorkFormSheet(
    viewModel: WorkFormViewModel,
    usesHours: Boolean,
    onDismissRequest: () -> Unit,
    isEdit: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onDismissRequest()
    }
    // The title takes the focus at the opening only, not when coming back from step 2.
    var titleFocused by remember { mutableStateOf(false) }
    val confirmation = state.confirmation

    BottomSheetForm(
        title = stringResource(
            when {
                confirmation != null -> R.string.work_form_confirm_title
                isEdit -> R.string.work_form_edit_title
                else -> R.string.work_form_title
            },
        ),
        onDismissRequest = onDismissRequest,
    ) {
        // The actions are inside the padded column, so the keyboard never covers them.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state.loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                // The work to edit could not be loaded: no empty fields to fill in.
                isEdit && state.original == null -> {
                    FailureText(state.failure)
                    TextButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .align(Alignment.End)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }

                confirmation == null -> {
                    WorkFields(
                        state = state,
                        usesHours = usesHours,
                        onTitleChange = viewModel::onTitleChange,
                        onStatusChange = viewModel::onStatusChange,
                        onDateChange = viewModel::onDateChange,
                        onKmChange = viewModel::onKmChange,
                        onHoursChange = viewModel::onHoursChange,
                        onNotesChange = viewModel::onNotesChange,
                        focusTitle = !titleFocused && !isEdit,
                        onTitleFocused = { titleFocused = true },
                    )
                    FailureText(state.failure)
                    ActionsRow(
                        backLabel = R.string.action_cancel,
                        onBack = onDismissRequest,
                        backEnabled = true,
                        onSave = viewModel::proceed,
                        saveEnabled = state.canProceed,
                    )
                }

                else -> {
                    WorkSummary(
                        state = state,
                        confirmation = confirmation,
                        onAddReadingChange = viewModel::onAddReadingChange,
                    )
                    FailureText(state.failure)
                    ActionsRow(
                        backLabel = R.string.work_form_back,
                        onBack = viewModel::back,
                        backEnabled = !state.busy && !state.saved,
                        onSave = viewModel::confirm,
                        saveEnabled = state.canConfirm,
                    )
                }
            }
        }
    }
}

/** The fields of a work, shared by this panel and by the closure with "Crea lavoro". */
@Composable
internal fun WorkFields(
    state: WorkFormState,
    usesHours: Boolean,
    onTitleChange: (String) -> Unit,
    onStatusChange: (WorkStatus) -> Unit,
    onDateChange: (LocalDate?) -> Unit,
    onKmChange: (String) -> Unit,
    onHoursChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    focusTitle: Boolean = false,
    onTitleFocused: () -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }

    val titleError = when {
        WorkFormError.TitleEmpty in state.errors -> stringResource(R.string.work_error_title_empty)
        WorkFormError.TitleTooLong in state.errors ->
            stringResource(R.string.work_error_title_too_long, WorkValidator.TITLE_MAX_LENGTH)
        else -> null
    }
    OutlinedTextField(
        value = state.title,
        onValueChange = onTitleChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        label = { Text(stringResource(R.string.work_field_title)) },
        singleLine = true,
        isError = titleError != null,
        supportingText = titleError?.let { message -> { Text(message) } },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next,
        ),
    )
    LaunchedEffect(Unit) {
        if (focusTitle) {
            focusRequester.requestFocus()
            onTitleFocused()
        }
    }

    Column {
        Text(text = stringResource(R.string.work_field_status), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WorkStatus.entries.forEach { status ->
                FilterChip(
                    selected = state.status == status,
                    onClick = { onStatusChange(status) },
                    label = { Text(stringResource(statusRes(status))) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }

    WorkDateField(state = state, onDateChange = onDateChange)

    val kmError = when {
        WorkFormError.KmEmpty in state.errors -> R.string.reading_error_km_empty
        WorkFormError.KmInvalid in state.errors -> R.string.reading_error_km_invalid
        WorkFormError.KmTooHigh in state.errors -> R.string.reading_error_km_too_high
        else -> null
    }
    OutlinedTextField(
        value = state.km,
        onValueChange = onKmChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.reading_field_km)) },
        suffix = { Text(stringResource(R.string.unit_km)) },
        singleLine = true,
        isError = kmError != null,
        supportingText = kmError?.let { res -> { Text(stringResource(res)) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )

    if (usesHours) {
        val hoursError = when {
            WorkFormError.HoursInvalid in state.errors -> R.string.reading_error_hours_invalid
            WorkFormError.HoursTooHigh in state.errors -> R.string.reading_error_hours_too_high
            else -> null
        }
        OutlinedTextField(
            value = state.hours,
            onValueChange = onHoursChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.reading_field_hours)) },
            suffix = { Text(stringResource(R.string.unit_hours)) },
            singleLine = true,
            isError = hoursError != null,
            supportingText = hoursError?.let { res -> { Text(stringResource(res)) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
    }

    OutlinedTextField(
        value = state.notes,
        onValueChange = onNotesChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.work_field_notes)) },
        maxLines = 5,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/** Optional work date, future ones included; it can be removed. */
@Composable
private fun WorkDateField(state: WorkFormState, onDateChange: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val invalid = WorkFormError.DateOutOfRange in state.errors

    Column {
        // Read-only field with a transparent layer on top: a tap opens the date picker.
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.date?.let(OdometerFormat::formatDate).orEmpty(),
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.work_field_date)) },
                singleLine = true,
                trailingIcon = { Icon(imageVector = Icons.Filled.DateRange, contentDescription = null) },
                isError = invalid,
                supportingText = if (invalid) {
                    { Text(stringResource(R.string.work_error_date)) }
                } else {
                    null
                },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(onClickLabel = stringResource(R.string.reading_pick_date)) { picking = true },
            )
        }
        if (state.date != null) {
            TextButton(
                onClick = { onDateChange(null) },
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.work_date_clear))
            }
        }
    }

    if (picking) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = OdometerFormat.dateToPickerMillis(state.date ?: state.today),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onDateChange(OdometerFormat.pickerMillisToDate(it))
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

@Composable
private fun WorkSummary(
    state: WorkFormState,
    confirmation: WorkConfirmation,
    onAddReadingChange: (Boolean) -> Unit,
) {
    val locale = currentLocale()
    val proposal = confirmation.proposal
    val enabled = !state.busy && !state.saved

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = confirmation.values.title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(
                R.string.work_form_proposal_date,
                OdometerFormat.formatDate(proposal.input.readingDate),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = state.addReading,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onAddReadingChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.closure_update_counter), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = readingText(proposal.input.kmM, proposal.input.hoursS, locale),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = state.addReading, onCheckedChange = null, enabled = enabled)
    }

    if (proposal.lower.any) {
        Text(
            text = stringResource(R.string.closure_counter_lower, stringResource(lowerRes(proposal.lower))),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (confirmation.dateTaken) {
        Text(
            text = stringResource(R.string.work_form_date_taken),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FailureText(failure: WorkFormFailure?) {
    if (failure == null) return
    Text(
        text = stringResource(failureRes(failure)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun ActionsRow(
    @StringRes backLabel: Int,
    onBack: () -> Unit,
    backEnabled: Boolean,
    onSave: () -> Unit,
    saveEnabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack, enabled = backEnabled, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(backLabel))
        }
        Button(onClick = onSave, enabled = saveEnabled, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.work_form_save))
        }
    }
}

/** "12.430 km" or "12.430 km · 214,5 h". */
@Composable
private fun readingText(kmM: Long, hoursS: Long?, locale: Locale): String {
    val km = stringResource(R.string.value_km, OdometerFormat.formatKm(kmM, locale))
    val hours = hoursS?.let { stringResource(R.string.value_hours, OdometerFormat.formatHours(it, locale)) }
    return listOfNotNull(km, hours).joinToString(" · ")
}

@StringRes
internal fun statusRes(status: WorkStatus): Int = when (status) {
    WorkStatus.Todo -> R.string.work_status_todo
    WorkStatus.InProgress -> R.string.work_status_in_progress
    WorkStatus.Done -> R.string.work_status_done
}

@StringRes
private fun lowerRes(flags: LowerFlags): Int = when {
    flags.km && flags.hours -> R.string.reading_flag_both
    flags.hours -> R.string.reading_flag_hours
    else -> R.string.reading_flag_km
}

@StringRes
private fun failureRes(failure: WorkFormFailure): Int = when (failure) {
    WorkFormFailure.MotorcycleGone -> R.string.works_folder_error_moto_gone
    WorkFormFailure.FolderGone -> R.string.work_error_folder_gone
    WorkFormFailure.WorkGone -> R.string.work_error_work_gone
    WorkFormFailure.LoadFailed -> R.string.work_error_load_failed
    WorkFormFailure.Rejected -> R.string.works_folder_error_rejected
    WorkFormFailure.Unexpected -> R.string.works_folder_error_save_failed
}
