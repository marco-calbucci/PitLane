package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.works.WorkFields

/**
 * Step 3 of the closure: the work to create, then "Salva e chiudi". The buttons are inside the
 * scrolling column, so the keyboard never covers them. Nothing to draw without a work draft.
 */
@Composable
internal fun ClosureWorkStep(
    state: ClosureFormState,
    usesHours: Boolean,
    viewModel: ClosureViewModel,
    modifier: Modifier = Modifier,
) {
    val draft = state.workForm ?: return
    val preview = state.preview ?: return
    val failure = state.workFailure

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The folder is named after the maintenance, not after the title typed below.
        Text(
            text = stringResource(
                R.string.closure_work_destination,
                preview.entry.maintenance.title.trim(),
                stringResource(R.string.folder_system_maintenance),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        WorkFields(
            state = draft,
            usesHours = usesHours,
            onTitleChange = viewModel::onWorkTitleChange,
            onStatusChange = viewModel::onWorkStatusChange,
            onDateChange = viewModel::onWorkDateChange,
            onKmChange = viewModel::onWorkKmChange,
            onHoursChange = viewModel::onWorkHoursChange,
            onNotesChange = viewModel::onWorkNotesChange,
        )
        val message = when {
            failure == ClosureWorkFailure.InvalidFolderName -> R.string.closure_work_error_folder_name
            failure == ClosureWorkFailure.SystemFolderMissing -> R.string.closure_work_error_system_folder
            state.failed -> R.string.closure_failed
            else -> null
        }
        if (message != null) {
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = viewModel::back,
                enabled = state.canAct,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.closure_back))
            }
            Button(
                onClick = viewModel::saveWork,
                enabled = state.canAct,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.closure_work_save))
            }
        }
    }
}
