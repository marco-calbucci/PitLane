package it.marcocalbucci.pitlane.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.backup.BackupImportError
import it.marcocalbucci.pitlane.backup.BackupImportState
import it.marcocalbucci.pitlane.domain.model.BackupImportPreview
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy")

/** Progress, preview to confirm and outcome of an import. Nothing while idle. */
@Composable
fun BackupImportDialog(state: BackupImportState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    when (state) {
        BackupImportState.Idle -> Unit
        BackupImportState.Running -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.import_running)) },
            text = { CircularProgressIndicator() },
            confirmButton = {},
        )
        is BackupImportState.Confirm -> PreviewDialog(state.preview, onConfirm, onDismiss)
        is BackupImportState.Done -> MessageDialog(
            title = stringResource(R.string.import_done_title),
            message = if (state.missingFiles == 0) {
                stringResource(R.string.import_done)
            } else {
                stringResource(R.string.import_done_missing, state.missingFiles)
            },
            onDismiss = onDismiss,
        )
        is BackupImportState.Error -> MessageDialog(
            title = stringResource(R.string.import_error_title),
            message = errorText(state.error),
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun errorText(error: BackupImportError): String = when (error) {
    BackupImportError.NotABackup -> stringResource(R.string.import_error_not_a_backup)
    BackupImportError.NewerVersion -> stringResource(R.string.import_error_newer)
    is BackupImportError.Invalid -> stringResource(R.string.import_error_invalid, error.where)
    BackupImportError.RideInProgress -> stringResource(R.string.import_error_ride)
    BackupImportError.Failed -> stringResource(R.string.import_error_failed)
    BackupImportError.PickerUnavailable -> stringResource(R.string.import_error_picker)
}

@Composable
private fun PreviewDialog(preview: BackupImportPreview, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val info = preview.info
    val deletes = preview.deletesActiveMotorcycle
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_preview_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val date = info.exportedAt.atZone(ZoneId.systemDefault()).format(DATE_FORMAT)
                Text(stringResource(R.string.import_preview_date, date))
                preview.replacedMotorcycle?.let { name ->
                    if (deletes) {
                        Text(
                            text = stringResource(R.string.import_preview_deletes, name),
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text(stringResource(R.string.import_preview_replaced, name))
                    }
                }
                if (preview.addedMotorcycles.isNotEmpty()) {
                    Text(stringResource(R.string.import_preview_added_motos, preview.addedMotorcycles.joinToString()))
                }
                if (preview.skippedMotorcycles.isNotEmpty()) {
                    Text(stringResource(R.string.import_preview_skipped, preview.skippedMotorcycles.joinToString()))
                }
                Text(stringResource(R.string.import_preview_counts, preview.added, preview.updated, preview.deleted))
                if (!info.includesRides) Text(stringResource(R.string.import_preview_no_rides))
                if (info.missingAttachments.isNotEmpty()) {
                    Text(stringResource(R.string.import_preview_missing, info.missingAttachments.size))
                }
                if (preview.invalidSettings.isNotEmpty()) {
                    Text(stringResource(R.string.import_preview_settings, preview.invalidSettings.size))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(if (deletes) R.string.import_confirm_delete else R.string.import_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.import_cancel)) }
        },
    )
}

@Composable
private fun MessageDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.import_close)) } },
    )
}
