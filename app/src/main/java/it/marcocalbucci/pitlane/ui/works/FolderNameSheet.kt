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
import it.marcocalbucci.pitlane.ui.components.GlassCancelButton
import it.marcocalbucci.pitlane.ui.components.GlassPrimaryButton
import it.marcocalbucci.pitlane.ui.components.GlassTextField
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
import it.marcocalbucci.pitlane.domain.rules.FolderValidator
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** Name of a new folder or new name of an existing one. It closes itself once saved. */
@Composable
fun FolderNameSheet(
    viewModel: FolderNameViewModel,
    isRename: Boolean,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) onDismissRequest()
    }
    val focusRequester = remember { FocusRequester() }
    // Local, to open with the cursor at the end of the current name.
    var field by remember { mutableStateOf(TextFieldValue(state.name, TextRange(state.name.length))) }

    BottomSheetForm(
        title = stringResource(if (isRename) R.string.works_folder_rename_title else R.string.works_folder_new_title),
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
            GlassTextField(
                value = field,
                onValueChange = { value ->
                    // Moving the cursor must not clear the error.
                    if (value.text != field.text) viewModel.onNameChange(value.text)
                    field = value
                },
                modifier = Modifier.focusRequester(focusRequester),
                label = stringResource(R.string.works_folder_field_name),
                error = error?.let { stringResource(nameErrorRes(it), FolderValidator.NAME_MAX_LENGTH) },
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
                GlassCancelButton(text = stringResource(R.string.action_cancel), onClick = onDismissRequest)
                GlassPrimaryButton(
                    text = stringResource(R.string.works_folder_save),
                    onClick = { viewModel.save() },
                    enabled = state.canSave,
                )
            }
        }
    }
}

@StringRes
private fun nameErrorRes(error: FolderNameError): Int = when (error) {
    FolderNameError.Empty -> R.string.works_folder_error_name_empty
    FolderNameError.TooLong -> R.string.works_folder_error_name_too_long
    FolderNameError.InvalidParent -> R.string.works_folder_error_invalid_parent
    FolderNameError.MotorcycleGone -> R.string.works_folder_error_moto_gone
    FolderNameError.FolderGone -> R.string.works_folder_error_gone
    FolderNameError.SystemFolder -> R.string.works_folder_error_system
    FolderNameError.Rejected -> R.string.works_folder_error_rejected
    FolderNameError.Unexpected -> R.string.works_folder_error_save_failed
}
