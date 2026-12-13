package it.marcocalbucci.pitlane.ui.works

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** Choice of the new place of a folder: pick a row, then "Sposta". It closes itself once moved. */
@Composable
fun FolderMoveSheet(
    viewModel: FolderMoveViewModel,
    folderName: String,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.observeTree() }
    LaunchedEffect(state.done) {
        if (state.done) onDismissRequest()
    }
    val error = state.error
    val noDestination = !state.isBlocked && state.hasNoDestination
    // Nothing to confirm: only "Chiudi".
    val closeOnly = state.isBlocked || noDestination

    BottomSheetForm(
        title = stringResource(R.string.works_folder_move_title),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(onClick = onDismissRequest, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (closeOnly) R.string.action_close else R.string.action_cancel))
            }
            if (!closeOnly) {
                Button(
                    onClick = viewModel::move,
                    enabled = state.canConfirm,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.works_folder_move_confirm))
                }
            }
        },
    ) {
        if (noDestination) {
            Text(
                text = stringResource(R.string.works_folder_move_none),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else if (!state.isBlocked) {
            Text(
                text = stringResource(R.string.works_folder_move_message, folderName),
                style = MaterialTheme.typography.bodyLarge,
            )
            val rootName = stringResource(R.string.works_root)
            // Takes only the space left by the actions, which stay visible with a long tree.
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(
                    items = state.destinations.orEmpty(),
                    key = { "destination-${it.folderId.orEmpty()}" },
                ) { destination ->
                    DestinationRow(
                        destination = destination,
                        name = destination.name ?: rootName,
                        selected = state.selected == MoveTarget(destination.folderId),
                        enabled = !state.moving && destination.kind == DestinationKind.Selectable,
                        onSelect = { viewModel.select(destination.folderId) },
                    )
                }
            }
        }
        if (error != null && !noDestination) {
            Text(
                text = stringResource(moveErrorRes(error)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@StringRes
private fun moveErrorRes(error: FolderMoveError): Int = when (error) {
    FolderMoveError.FolderGone -> R.string.works_folder_error_gone
    FolderMoveError.SystemFolder -> R.string.works_folder_error_system
    FolderMoveError.LoadFailed -> R.string.works_folder_move_error_load
    FolderMoveError.DestinationGone -> R.string.works_folder_move_error_destination_gone
    FolderMoveError.DestinationOtherMotorcycle -> R.string.works_folder_move_error_other_moto
    FolderMoveError.DestinationSystem -> R.string.works_folder_move_error_destination_system
    FolderMoveError.DestinationCycle -> R.string.works_folder_move_error_cycle
    FolderMoveError.Rejected -> R.string.works_folder_error_rejected
    FolderMoveError.Unexpected -> R.string.works_folder_move_error_failed
}
