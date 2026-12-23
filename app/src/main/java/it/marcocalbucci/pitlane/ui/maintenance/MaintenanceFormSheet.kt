package it.marcocalbucci.pitlane.ui.maintenance

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.components.GlassCancelButton
import it.marcocalbucci.pitlane.ui.components.GlassPrimaryButton

/**
 * "Nuova manutenzione" / "Modifica manutenzione" panel. Closes itself when the maintenance is
 * saved. The fields are in [MaintenanceForm]; a line under them, always visible, says that some
 * fields need attention. A blocked edit shows only its reason. Loading is a plain empty space:
 * the read is local, so no spinner.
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
        title = stringResource(
            if (viewModel.isEdit) R.string.maintenance_form_edit_title else R.string.maintenance_form_title,
        ),
        subtitle = stringResource(
            if (viewModel.isEdit) R.string.maintenance_form_subtitle_edit else R.string.maintenance_form_subtitle_new,
        ),
        onDismissRequest = onDismissRequest,
        actions = {
            GlassCancelButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismissRequest,
            )
            GlassPrimaryButton(
                text = stringResource(R.string.maintenance_save),
                onClick = viewModel::submit,
                enabled = state.canSave,
            )
        },
    ) {
        val blocked = state.blocked
        when {
            state.loading -> Spacer(modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp))

            blocked != null -> Text(
                text = stringResource(blockedRes(blocked)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )

            else -> {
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
    }
}

@StringRes
private fun blockedRes(block: MaintenanceFormBlock): Int = when (block) {
    MaintenanceFormBlock.NotEditable -> R.string.maintenance_edit_not_editable
    MaintenanceFormBlock.NotFound -> R.string.maintenance_edit_not_found
    MaintenanceFormBlock.LoadFailed -> R.string.maintenance_edit_load_failed
}
