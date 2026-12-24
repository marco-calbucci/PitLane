package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.GlassCancelButton
import it.marcocalbucci.pitlane.ui.components.GlassPrimaryButton
import it.marcocalbucci.pitlane.domain.usecase.WorkDestination
import it.marcocalbucci.pitlane.ui.works.DestinationKind
import it.marcocalbucci.pitlane.ui.works.DestinationRow
import it.marcocalbucci.pitlane.ui.works.FolderDestination
import it.marcocalbucci.pitlane.ui.works.WorkFields

/**
 * Step 3 of the closure: the folder and the work to create, then "Salva e chiudi". The buttons are
 * inside the scrolling column, so the keyboard never covers them. Nothing to draw without a work
 * draft.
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
    LaunchedEffect(viewModel) { viewModel.observeFolders() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderSelector(
            state = state,
            // The new folder is named after the maintenance, not after the title typed below.
            newFolderName = stringResource(
                R.string.closure_work_folder_new,
                preview.entry.maintenance.title.trim(),
                stringResource(R.string.folder_system_maintenance),
            ),
            onToggle = viewModel::onToggleFolderPicker,
            onSelect = viewModel::onDestinationChange,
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
            failure == ClosureWorkFailure.FolderGone -> R.string.closure_work_folder_gone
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
            GlassCancelButton(
                text = stringResource(R.string.closure_back),
                onClick = { viewModel.back() },
                enabled = state.canAct,
            )
            GlassPrimaryButton(
                text = stringResource(R.string.closure_work_save),
                onClick = { viewModel.saveWork() },
                enabled = state.canAct,
            )
        }
    }
}

/**
 * Closed: the current choice and "Cambia". Open: the new folder first, then the folders of the
 * motorcycle. A plain column, because the step already scrolls.
 */
@Composable
private fun FolderSelector(
    state: ClosureFormState,
    newFolderName: String,
    onToggle: () -> Unit,
    onSelect: (WorkDestination) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val destination = state.destination

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.closure_work_folder_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (!state.pickingFolder) {
                    Text(
                        text = if (destination == WorkDestination.NewMaintenanceFolder) {
                            newFolderName
                        } else {
                            state.selectedFolder?.name.orEmpty()
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            TextButton(
                onClick = {
                    // Opening: the keyboard would cover the list.
                    if (!state.pickingFolder) focusManager.clearFocus()
                    onToggle()
                },
                enabled = state.canAct,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(
                        if (state.pickingFolder) R.string.action_cancel else R.string.closure_work_folder_change,
                    ),
                )
            }
        }
        if (state.pickingFolder) {
            FolderList(state = state, newFolderName = newFolderName, onSelect = onSelect)
        }
    }
}

@Composable
private fun FolderList(
    state: ClosureFormState,
    newFolderName: String,
    onSelect: (WorkDestination) -> Unit,
) {
    val destination = state.destination
    val folders = state.folders

    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
        DestinationRow(
            destination = FolderDestination(
                folderId = null,
                name = newFolderName,
                depth = 0,
                kind = DestinationKind.Selectable,
            ),
            name = newFolderName,
            selected = destination == WorkDestination.NewMaintenanceFolder,
            enabled = state.canAct,
            onSelect = { onSelect(WorkDestination.NewMaintenanceFolder) },
        )
        folders.orEmpty().forEach { folder ->
            val folderId = folder.folderId ?: return@forEach
            key(folderId) {
                DestinationRow(
                    destination = folder,
                    name = folder.name.orEmpty(),
                    selected = (destination as? WorkDestination.Existing)?.folderId == folderId,
                    enabled = state.canAct && folder.kind == DestinationKind.Selectable,
                    onSelect = { onSelect(WorkDestination.Existing(folderId)) },
                )
            }
        }
    }
    when {
        state.foldersFailed -> Text(
            text = stringResource(R.string.closure_work_folder_load_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        folders == null -> {
            val loading = stringResource(R.string.closure_work_folder_loading)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(text = loading, style = MaterialTheme.typography.bodyMedium)
            }
        }
        folders.none { it.kind == DestinationKind.Selectable } -> Text(
            text = stringResource(R.string.closure_work_folder_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
