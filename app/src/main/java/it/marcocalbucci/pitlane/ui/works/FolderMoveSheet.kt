package it.marcocalbucci.pitlane.ui.works

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder as FolderIcon
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/** Deeper levels share the same indentation, so names keep room on narrow screens. */
private const val MAX_INDENT_DEPTH = 6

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

@Composable
private fun DestinationRow(
    destination: FolderDestination,
    name: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val color = if (destination.kind == DestinationKind.Selectable) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp)
            .padding(start = (minOf(destination.depth, MAX_INDENT_DEPTH) * 24).dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The whole row is the control.
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Icon(
            imageVector = Icons.Filled.FolderIcon,
            contentDescription = null,
            tint = color,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.titleMedium, color = color)
            if (destination.kind == DestinationKind.Current) {
                Text(
                    text = stringResource(R.string.works_folder_move_current),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
