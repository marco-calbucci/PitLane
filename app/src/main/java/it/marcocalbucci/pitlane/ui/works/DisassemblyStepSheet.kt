package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import it.marcocalbucci.pitlane.domain.rules.DisassemblyError
import it.marcocalbucci.pitlane.domain.rules.DisassemblyValidator
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** The panel of a disassembly step: title and notes. It closes itself once saved. */
@Composable
fun DisassemblyStepSheet(
    viewModel: DisassemblyStepViewModel,
    isEdit: Boolean,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) onDismissRequest()
    }
    val focusRequester = remember { FocusRequester() }
    // Local, to open with the cursor at the end of the current title.
    var titleField by remember {
        mutableStateOf(TextFieldValue(state.title, TextRange(state.title.length)))
    }

    BottomSheetForm(
        title = stringResource(if (isEdit) R.string.work_step_edit_title else R.string.work_step_new_title),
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
            val titleError = state.titleError
            OutlinedTextField(
                value = titleField,
                onValueChange = { value ->
                    // Moving the cursor must not clear the error.
                    if (value.text != titleField.text) viewModel.onTitleChange(value.text)
                    titleField = value
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = { Text(stringResource(R.string.work_field_title)) },
                singleLine = true,
                isError = titleError != null,
                supportingText = titleError?.let { error ->
                    {
                        Text(
                            when (error) {
                                DisassemblyError.TitleEmpty ->
                                    stringResource(R.string.work_error_title_empty)
                                DisassemblyError.TitleTooLong -> stringResource(
                                    R.string.work_error_title_too_long,
                                    DisassemblyValidator.TITLE_MAX_LENGTH,
                                )
                            },
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.work_field_notes)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            state.error?.let { error ->
                Text(
                    text = stringResource(
                        when (error) {
                            StepFormError.NotFound -> R.string.work_text_error_not_found
                            StepFormError.Rejected -> R.string.works_folder_error_rejected
                            StepFormError.Unexpected -> R.string.works_folder_error_save_failed
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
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
