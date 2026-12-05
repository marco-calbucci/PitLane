package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/**
 * "Nuova manutenzione" panel. Closes itself when the maintenance is saved. The fields are in
 * [MaintenanceForm]; a line under them, always visible, says that some fields need attention.
 */
@Composable
fun MaintenanceFormSheet(
    viewModel: MaintenanceFormViewModel,
    usesHours: Boolean,
    onDismissRequest: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onDismissRequest()
    }

    BottomSheetForm(
        title = stringResource(R.string.maintenance_form_title),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(onClick = viewModel::submit, enabled = !state.busy) {
                Text(stringResource(R.string.maintenance_save))
            }
        },
    ) {
        MaintenanceForm(
            state = state,
            usesHours = usesHours,
            onEdit = viewModel::edit,
            // The fields scroll, the summary and the actions below stay visible (also with the keyboard open).
            modifier = Modifier.weight(1f, fill = false),
        )
        if (state.errors.isNotEmpty()) {
            Text(
                text = stringResource(R.string.maintenance_errors_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.failed) {
            Text(
                text = stringResource(R.string.maintenance_save_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
