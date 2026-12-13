package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet

/**
 * The "Smontaggio" section of the work detail: sections with their steps (read only until 6e-3).
 * With [enabled] false nothing can be touched.
 */
@Composable
fun DisassemblyBlock(
    viewModel: WorkDisassemblyViewModel,
    enabled: Boolean,
    onAdd: () -> Unit,
    onRename: (sectionId: String, title: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.observeSections() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.work_disassembly_title),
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
                                R.string.work_disassembly_reorder_done
                            } else {
                                R.string.work_disassembly_reorder
                            },
                        ),
                    )
                }
            }
        }

        if (state.failed) BlockError(stringResource(R.string.work_disassembly_failed))
        if (state.loadFailed) BlockError(stringResource(R.string.work_disassembly_load_failed))
        if (state.isEmpty) {
            Text(
                text = stringResource(R.string.work_disassembly_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.rows.forEach { section ->
            // The open menu follows its section when the order changes.
            key(section.id) {
                SectionView(
                    section = section,
                    reordering = state.reordering,
                    enabled = enabled,
                    onMove = { viewModel.move(section.id, it) },
                    onRename = { onRename(section.id, section.title) },
                    onDelete = { viewModel.askDelete(section.id) },
                )
            }
        }

        TextButton(
            onClick = onAdd,
            enabled = enabled && state.sections != null && !state.loadFailed,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.work_section_add))
        }
    }

    state.deleteTarget?.let { section ->
        val steps = section.steps.size
        ConfirmSheet(
            title = stringResource(R.string.work_section_delete_title),
            // Italian has no "zero" plural form: an empty section has its own text.
            message = if (steps == 0) {
                stringResource(R.string.work_section_delete_message, section.title)
            } else {
                pluralStringResource(R.plurals.work_section_delete_message_steps, steps, section.title, steps)
            },
            confirmLabel = stringResource(R.string.work_section_delete_confirm),
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
            destructive = true,
        )
    }
}

@Composable
private fun SectionView(
    section: SectionRow,
    reordering: Boolean,
    enabled: Boolean,
    onMove: (MoveDirection) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (reordering) {
                IconButton(onClick = { onMove(MoveDirection.Up) }, enabled = enabled && section.canMoveUp) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.work_section_move_up, section.title),
                    )
                }
                IconButton(onClick = { onMove(MoveDirection.Down) }, enabled = enabled && section.canMoveDown) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.work_section_move_down, section.title),
                    )
                }
            } else {
                // The box keeps the menu anchored to its button.
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.work_section_options, section.title),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.work_section_rename)) },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.work_section_delete)) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
        section.steps.forEach { StepView(it) }
    }
}

/** Number, title and notes, read together by the screen reader. */
@Composable
private fun StepView(step: StepRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.work_step_number, step.number),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.widthIn(min = 24.dp),
        )
        Column {
            Text(text = step.title, style = MaterialTheme.typography.bodyLarge)
            step.notes?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BlockError(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}
