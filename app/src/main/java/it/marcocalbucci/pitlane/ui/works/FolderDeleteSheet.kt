package it.marcocalbucci.pitlane.ui.works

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
 * Confirmation of the deletion of a folder. A folder that is not empty shows what is inside and
 * can only be closed. [onDeleted] is called once the deletion is written.
 */
@Composable
fun FolderDeleteSheet(
    viewModel: FolderDeleteViewModel,
    folderName: String,
    onDismissRequest: () -> Unit,
    onDeleted: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        if (state == FolderDeleteState.Done) onDeleted()
    }
    val current = state
    // Nothing left to confirm: only "Chiudi".
    val closeOnly = current is FolderDeleteState.NotEmpty ||
        (current is FolderDeleteState.Failed && !current.error.canRetry)

    BottomSheetForm(
        title = stringResource(
            if (current is FolderDeleteState.NotEmpty) {
                R.string.works_folder_not_empty_title
            } else {
                R.string.works_folder_delete_title
            },
        ),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(
                onClick = onDismissRequest,
                enabled = current != FolderDeleteState.Deleting,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (closeOnly) R.string.action_close else R.string.action_cancel))
            }
            if (!closeOnly) {
                Button(
                    onClick = viewModel::confirm,
                    enabled = current.canConfirm,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.works_folder_delete_confirm))
                }
            }
        },
    ) {
        if (current is FolderDeleteState.NotEmpty) {
            Text(
                text = stringResource(R.string.works_folder_not_empty_message, folderName),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.works_folder_not_empty_subfolders, current.subfolders),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.works_folder_not_empty_works, current.works),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.works_folder_not_empty_archived),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = stringResource(R.string.works_folder_delete_message, folderName),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (current is FolderDeleteState.Failed) {
                Text(
                    text = stringResource(deleteErrorRes(current.error)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@StringRes
private fun deleteErrorRes(error: FolderDeleteError): Int = when (error) {
    FolderDeleteError.FolderGone -> R.string.works_folder_error_gone
    FolderDeleteError.SystemFolder -> R.string.works_folder_error_system
    FolderDeleteError.Rejected -> R.string.works_folder_error_rejected
    FolderDeleteError.Unexpected -> R.string.works_folder_error_delete_failed
}
