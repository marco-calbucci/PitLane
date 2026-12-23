package it.marcocalbucci.pitlane.ui.rides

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
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** Name of a new ride folder or favorite, or new name of an existing one. It closes itself once saved. */
@Composable
fun RideNameSheet(
    viewModel: RideNameViewModel,
    kind: RideNameKind,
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
            GlassTextField(
                value = field,
                onValueChange = { value ->
                    // Moving the cursor must not clear the error.
                    if (value.text != field.text) viewModel.onNameChange(value.text)
                    field = value
                },
                modifier = Modifier.focusRequester(focusRequester),
                label = stringResource(R.string.rides_name_field),
                error = error?.let { stringResource(errorRes(it), kind.maxLength()) },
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
                    text = stringResource(R.string.rides_name_save),
                    onClick = { viewModel.save() },
                    enabled = state.canSave,
                )
            }
        }
    }
}

@StringRes
private fun titleRes(kind: RideNameKind): Int = when (kind) {
    RideNameKind.NewFolder -> R.string.rides_folder_new_title
    RideNameKind.RenameFolder -> R.string.rides_folder_rename_title
    RideNameKind.NewFavorite -> R.string.rides_favorite_new_title
    RideNameKind.RenameFavorite -> R.string.rides_favorite_rename_title
}

@StringRes
private fun errorRes(error: RideNameError): Int = when (error) {
    RideNameError.Empty -> R.string.rides_name_error_empty
    RideNameError.TooLong -> R.string.rides_name_error_too_long
    RideNameError.MotorcycleGone -> R.string.rides_name_error_moto_gone
    RideNameError.TargetGone -> R.string.rides_name_error_gone
    RideNameError.Rejected -> R.string.rides_name_error_rejected
    RideNameError.Unexpected -> R.string.rides_name_error_failed
}
