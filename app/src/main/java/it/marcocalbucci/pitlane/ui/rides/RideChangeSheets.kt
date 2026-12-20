package it.marcocalbucci.pitlane.ui.rides

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** Notes of a saved ride (free text, no limit). It closes itself once saved. */
@Composable
fun RideNotesSheet(
    viewModel: RideNotesViewModel,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) onDismissRequest()
    }

    BottomSheetForm(
        title = stringResource(R.string.ride_notes_title),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val error = state.error
            OutlinedTextField(
                value = state.text,
                onValueChange = viewModel::onTextChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ride_notes_field)) },
                minLines = 3,
                maxLines = 8,
                isError = error != null,
                supportingText = if (error != null) {
                    { Text(stringResource(changeErrorRes(error))) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismissRequest, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(if (error?.blocking == true) R.string.action_close else R.string.action_cancel))
                }
                Button(
                    onClick = viewModel::save,
                    enabled = state.canSave,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.ride_notes_save))
                }
            }
        }
    }
}

/**
 * Folder or favorite of a saved ride: tapping a row writes it. For a favorite, [onNewFavorite] opens
 * the panel that creates a new favorite from this ride. It closes itself once written.
 */
@Composable
fun RideChoiceSheet(
    viewModel: RideChoiceViewModel,
    kind: RideChoiceKind,
    options: List<RideChoiceOption>,
    onDismissRequest: () -> Unit,
    onNewFavorite: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) onDismissRequest()
    }

    BottomSheetForm(
        title = stringResource(
            if (kind == RideChoiceKind.Folder) R.string.ride_choice_folder_title else R.string.ride_choice_favorite_title,
        ),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(onClick = onDismissRequest, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_close))
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = state.canChoose) { viewModel.choose(option.id) }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = option.label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (option.selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.ride_choice_current),
                        )
                    }
                }
            }
            if (kind == RideChoiceKind.Favorite) {
                TextButton(
                    onClick = onNewFavorite,
                    enabled = state.canChoose,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.ride_choice_favorite_new))
                }
            }
        }
        state.error?.let { error ->
            Text(
                text = stringResource(changeErrorRes(error)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@StringRes
private fun changeErrorRes(error: RideChangeError): Int = when (error) {
    RideChangeError.RideGone -> R.string.ride_change_error_ride_gone
    RideChangeError.TargetGone -> R.string.ride_change_error_target_gone
    RideChangeError.Rejected -> R.string.ride_change_error_rejected
    RideChangeError.Unexpected -> R.string.ride_change_error_failed
}
