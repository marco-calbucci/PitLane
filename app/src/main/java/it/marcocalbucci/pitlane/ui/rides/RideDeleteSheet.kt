package it.marcocalbucci.pitlane.ui.rides

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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

/**
 * Confirmation of the deletion of a ride folder, a favorite or a saved ride. A folder that is not
 * empty shows what is inside and can only be closed. [onDeleted] is called once the deletion is written.
 */
@Composable
fun RideDeleteSheet(
    viewModel: RideDeleteViewModel,
    request: RideDeleteRequest,
    onDismissRequest: () -> Unit,
    onDeleted: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        if (state == RideDeleteState.Done) onDeleted()
    }
    val current = state

    BottomSheetForm(
        title = stringResource(titleRes(request.kind, current)),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(
                onClick = onDismissRequest,
                enabled = current != RideDeleteState.Deleting,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (current.closeOnly) R.string.action_close else R.string.action_cancel))
            }
            if (!current.closeOnly) {
                Button(
                    onClick = viewModel::confirm,
                    enabled = current.canConfirm,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.rides_delete_confirm))
                }
            }
        },
    ) {
        if (current is RideDeleteState.NotEmpty) {
            Text(
                text = stringResource(R.string.rides_delete_folder_not_empty_message, request.name),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.rides_delete_folder_not_empty_rides, current.savedRides),
                style = MaterialTheme.typography.titleMedium,
            )
            if (current.recording) {
                Text(
                    text = stringResource(R.string.rides_delete_folder_not_empty_recording),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(text = stringResource(messageRes(request.kind), request.name), style = MaterialTheme.typography.bodyLarge)
            if (request.kind == RideDeleteKind.Ride && request.readingKept) {
                Text(
                    text = stringResource(R.string.rides_delete_ride_reading_kept),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (current is RideDeleteState.Failed) {
                Text(
                    text = stringResource(errorRes(current.error)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@StringRes
private fun titleRes(kind: RideDeleteKind, state: RideDeleteState): Int = when {
    state is RideDeleteState.NotEmpty -> R.string.rides_delete_folder_not_empty_title
    kind == RideDeleteKind.Folder -> R.string.rides_delete_folder_title
    kind == RideDeleteKind.Favorite -> R.string.rides_delete_favorite_title
    else -> R.string.rides_delete_ride_title
}

/** The messages of a folder and a favorite take the name as argument; the one of a ride ignores it. */
@StringRes
private fun messageRes(kind: RideDeleteKind): Int = when (kind) {
    RideDeleteKind.Folder -> R.string.rides_delete_folder_message
    RideDeleteKind.Favorite -> R.string.rides_delete_favorite_message
    RideDeleteKind.Ride -> R.string.rides_delete_ride_message
}

@StringRes
private fun errorRes(error: RideDeleteError): Int = when (error) {
    RideDeleteError.Gone -> R.string.rides_delete_error_gone
    RideDeleteError.SystemFolder -> R.string.rides_delete_error_system
    RideDeleteError.InUseByRecording -> R.string.rides_delete_error_in_use
    RideDeleteError.Rejected -> R.string.rides_delete_error_rejected
    RideDeleteError.Unexpected -> R.string.rides_delete_error_failed
}
