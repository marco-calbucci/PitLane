package it.marcocalbucci.pitlane.ui.works

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** A panel with one text field. It closes itself once saved. */
@Composable
fun WorkTextSheet(
    viewModel: WorkTextViewModel,
    kind: WorkTextKind,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) onDismissRequest()
    }
    val focusRequester = remember { FocusRequester() }
    // Local, to open with the cursor at the end of the current text.
    var field by remember { mutableStateOf(TextFieldValue(state.text, TextRange(state.text.length))) }

    BottomSheetForm(
        title = stringResource(titleRes(kind)),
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
            val error = state.error
            OutlinedTextField(
                value = field,
                onValueChange = { value ->
                    // Moving the cursor must not clear the error.
                    if (value.text != field.text) viewModel.onTextChange(value.text)
                    field = value
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = { Text(stringResource(fieldRes(kind))) },
                singleLine = true,
                isError = error != null,
                supportingText = if (error != null) {
                    { Text(stringResource(errorRes(error, kind), kind.maxLength)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { viewModel.save() }),
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismissRequest, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = viewModel::save,
                    enabled = state.canSave,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.work_text_save))
                }
            }
        }
    }
}

@StringRes
private fun titleRes(kind: WorkTextKind): Int = when (kind) {
    WorkTextKind.NewChecklistItem -> R.string.work_checklist_new_title
    WorkTextKind.EditChecklistItem -> R.string.work_checklist_edit_title
    WorkTextKind.NewSection -> R.string.work_section_new_title
    WorkTextKind.RenameSection -> R.string.work_section_rename_title
}

/** A checklist item has a text, a section has a title. */
private val WorkTextKind.isTitle: Boolean
    get() = this == WorkTextKind.NewSection || this == WorkTextKind.RenameSection

@StringRes
private fun fieldRes(kind: WorkTextKind): Int =
    if (kind.isTitle) R.string.work_field_title else R.string.work_text_field

@StringRes
private fun errorRes(error: WorkTextError, kind: WorkTextKind): Int = when (error) {
    WorkTextError.Empty ->
        if (kind.isTitle) R.string.work_error_title_empty else R.string.work_text_error_empty
    WorkTextError.TooLong ->
        if (kind.isTitle) R.string.work_error_title_too_long else R.string.work_text_error_too_long
    WorkTextError.NotFound -> R.string.work_text_error_not_found
    WorkTextError.Rejected -> R.string.works_folder_error_rejected
    WorkTextError.Unexpected -> R.string.works_folder_error_save_failed
}
