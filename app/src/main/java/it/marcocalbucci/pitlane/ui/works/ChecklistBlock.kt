package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet

/** The "Checklist" section of the work detail. With [enabled] false nothing can be touched. */
@Composable
fun ChecklistBlock(
    viewModel: WorkChecklistViewModel,
    enabled: Boolean,
    onAdd: () -> Unit,
    onEdit: (itemId: String, text: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.observeItems() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.work_checklist_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (state.canReorder) {
                TextButton(onClick = viewModel::toggleReordering, enabled = enabled) {
                    Text(
                        stringResource(
                            if (state.reordering) {
                                R.string.work_checklist_reorder_done
                            } else {
                                R.string.work_checklist_reorder
                            },
                        ),
                    )
                }
            }
        }

        if (state.failed) ErrorText(stringResource(R.string.work_checklist_failed))
        if (state.loadFailed) ErrorText(stringResource(R.string.work_checklist_load_failed))
        if (state.isEmpty) {
            Text(
                text = stringResource(R.string.work_checklist_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.rows.forEach { row ->
            // The open menu follows its item when the order changes.
            key(row.id) {
                ChecklistItemRow(
                    row = row,
                    reordering = state.reordering,
                    enabled = enabled,
                    onToggle = { viewModel.toggle(row.id) },
                    onMove = { viewModel.move(row.id, it) },
                    onEdit = { onEdit(row.id, row.text) },
                    onDelete = { viewModel.askDelete(row.id) },
                )
            }
        }

        TextButton(
            onClick = onAdd,
            enabled = enabled && state.items != null && !state.loadFailed,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.work_checklist_add))
        }
    }

    state.deleteTarget?.let { item ->
        ConfirmSheet(
            title = stringResource(R.string.work_checklist_delete_title),
            message = stringResource(R.string.work_checklist_delete_message, item.text),
            confirmLabel = stringResource(R.string.work_checklist_delete_confirm),
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
            destructive = true,
        )
    }
}

@Composable
private fun ChecklistItemRow(
    row: ChecklistRow,
    reordering: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onMove: (MoveDirection) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Box and text are one control for the screen reader.
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .toggleable(
                    value = row.done,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                )
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = row.done, onCheckedChange = null, enabled = enabled)
            Text(text = row.text, style = MaterialTheme.typography.bodyLarge)
        }
        if (reordering) {
            IconButton(onClick = { onMove(MoveDirection.Up) }, enabled = enabled && row.canMoveUp) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.work_checklist_move_up, row.text),
                )
            }
            IconButton(onClick = { onMove(MoveDirection.Down) }, enabled = enabled && row.canMoveDown) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.work_checklist_move_down, row.text),
                )
            }
        } else {
            // The box keeps the menu anchored to its button.
            Box {
                IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.work_checklist_options, row.text),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.work_checklist_edit)) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.work_checklist_delete)) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}
