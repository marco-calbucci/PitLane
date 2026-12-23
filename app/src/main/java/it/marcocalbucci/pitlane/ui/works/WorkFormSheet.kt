@file:OptIn(ExperimentalMaterial3Api::class)

package it.marcocalbucci.pitlane.ui.works

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import it.marcocalbucci.pitlane.domain.rules.WorkValidator
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.components.GlassCancelButton
import it.marcocalbucci.pitlane.ui.components.GlassPrimaryButton
import it.marcocalbucci.pitlane.ui.components.GlassTextField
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
    motorcycleName: String? = null,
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
        subtitle = motorcycleName,
        actions = {
            when {
                state.loading -> Unit

                isEdit && state.original == null -> GlassCancelButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismissRequest,
                )

                confirmation == null -> {
                    GlassCancelButton(text = stringResource(R.string.action_cancel), onClick = onDismissRequest)
                    GlassPrimaryButton(
                        text = stringResource(R.string.work_form_save),
                        onClick = viewModel::proceed,
                        enabled = state.canProceed,
                        icon = Icons.Filled.Check,
                    )
                }

                else -> {
                    GlassCancelButton(
                        text = stringResource(R.string.work_form_back),
                        onClick = viewModel::back,
                        enabled = !state.busy && !state.saved,
                    )
                    GlassPrimaryButton(
                        text = stringResource(R.string.work_form_save),
                        onClick = viewModel::confirm,
                        enabled = state.canConfirm,
                        icon = Icons.Filled.Check,
                    )
                }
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
                isEdit && state.original == null -> FailureText(state.failure)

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
                }

                else -> {
                    WorkSummary(
                        state = state,
                        confirmation = confirmation,
                        onAddReadingChange = viewModel::onAddReadingChange,
                    )
                    FailureText(state.failure)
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
    GlassTextField(
        value = state.title,
        onValueChange = onTitleChange,
        modifier = Modifier.focusRequester(focusRequester),
        label = stringResource(R.string.work_field_title),
        placeholder = stringResource(R.string.work_field_title_hint),
        error = titleError,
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

    StatusSelector(selected = state.status, onSelect = onStatusChange)

    WorkDateField(state = state, onDateChange = onDateChange)

    val kmError = when {
        WorkFormError.KmEmpty in state.errors -> R.string.reading_error_km_empty
        WorkFormError.KmInvalid in state.errors -> R.string.reading_error_km_invalid
        WorkFormError.KmTooHigh in state.errors -> R.string.reading_error_km_too_high
        else -> null
    }
    GlassTextField(
        value = state.km,
        onValueChange = onKmChange,
        label = stringResource(R.string.reading_field_km),
        suffix = stringResource(R.string.unit_km),
        error = kmError?.let { stringResource(it) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )

    if (usesHours) {
        val hoursError = when {
            WorkFormError.HoursInvalid in state.errors -> R.string.reading_error_hours_invalid
            WorkFormError.HoursTooHigh in state.errors -> R.string.reading_error_hours_too_high
            else -> null
        }
        GlassTextField(
            value = state.hours,
            onValueChange = onHoursChange,
            label = stringResource(R.string.reading_field_hours),
            suffix = stringResource(R.string.unit_hours),
            error = hoursError?.let { stringResource(it) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
    }

    GlassTextField(
        value = state.notes,
        onValueChange = onNotesChange,
        label = stringResource(R.string.work_field_notes),
        singleLine = false,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/** The three states of a work in one segmented bar. */
@Composable
private fun StatusSelector(selected: WorkStatus, onSelect: (WorkStatus) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.work_field_status).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.5.sp,
            ),
            color = colors.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceVariant)
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            WorkStatus.entries.forEach { status ->
                val isSelected = status == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) colors.surfaceContainerLowest else Color.Transparent)
                        .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(status) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(statusRes(status)),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Optional work date, future ones included; it can be removed. */
@Composable
private fun WorkDateField(state: WorkFormState, onDateChange: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val invalid = WorkFormError.DateOutOfRange in state.errors

    Column {
        // Read-only field with a transparent layer on top: a tap opens the date picker.
        Box(modifier = Modifier.fillMaxWidth()) {
            GlassTextField(
                value = state.date?.let(OdometerFormat::formatDate).orEmpty(),
                onValueChange = {},
                readOnly = true,
                label = stringResource(R.string.work_field_date),
                trailingIcon = { Icon(imageVector = Icons.Filled.DateRange, contentDescription = null) },
                error = if (invalid) stringResource(R.string.work_error_date) else null,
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
