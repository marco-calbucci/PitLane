package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.attachments.ThumbnailLoader
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

/**
 * The "Smontaggio" section of the work detail: sections with their steps and the attachments of
 * each step. With [enabled] false nothing can be touched.
 */
@Composable
fun DisassemblyBlock(
    viewModel: WorkDisassemblyViewModel,
    attachmentsViewModel: WorkAttachmentsViewModel,
    thumbnails: ThumbnailLoader,
    enabled: Boolean,
    onAdd: () -> Unit,
    onRename: (sectionId: String, title: String) -> Unit,
    onAddStep: (sectionId: String) -> Unit,
    onEditStep: (sectionId: String, step: StepRow) -> Unit,
    onTakeStepPhoto: (stepId: String) -> Unit,
    onPickStepMedia: (stepId: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val attachments by attachmentsViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.observeSections() }

    WorksSection(
        kicker = stringResource(R.string.work_ui_disassembly_kicker),
        title = stringResource(R.string.work_disassembly_title),
        count = if (state.rows.isEmpty()) {
            null
        } else {
            pluralStringResource(R.plurals.work_ui_section_count, state.rows.size, state.rows.size)
        },
        action = {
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
        },
    ) {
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
                    reorderingSteps = state.reorderingSectionId == section.id,
                    enabled = enabled,
                    canAddStep = enabled && !state.loadFailed,
                    onMove = { viewModel.move(section.id, it) },
                    onRename = { onRename(section.id, section.title) },
                    onDelete = { viewModel.askDelete(section.id) },
                    onAddStep = { onAddStep(section.id) },
                    onToggleStepReordering = { viewModel.toggleStepReordering(section.id) },
                    onMoveStep = viewModel::moveStepInSection,
                    onEditStep = { onEditStep(section.id, it) },
                    onDeleteStep = viewModel::askDeleteStep,
                    attachments = attachments,
                    attachmentsViewModel = attachmentsViewModel,
                    thumbnails = thumbnails,
                    onTakeStepPhoto = onTakeStepPhoto,
                    onPickStepMedia = onPickStepMedia,
                )
            }
        }

        AddLink(
            text = stringResource(R.string.work_section_add),
            onClick = onAdd,
            enabled = enabled && state.sections != null && !state.loadFailed,
        )
    }

    state.deleteTarget?.let { section ->
        val steps = section.steps.size
        ConfirmSheet(
            title = stringResource(R.string.work_section_delete_title),
            // Italian has no "zero" plural form: an empty section has its own text.
            message = withAttachmentsLine(
                if (steps == 0) {
                    stringResource(R.string.work_section_delete_message, section.title)
                } else {
                    pluralStringResource(R.plurals.work_section_delete_message_steps, steps, section.title, steps)
                },
                attachmentsLine(attachments.attachmentCountOf(section.steps.map { it.id })),
            ),
            confirmLabel = stringResource(R.string.work_section_delete_confirm),
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
            destructive = true,
        )
    }

    state.deleteStepTarget?.let { step ->
        ConfirmSheet(
            title = stringResource(R.string.work_step_delete_title),
            message = withAttachmentsLine(
                stringResource(R.string.work_step_delete_message, step.title),
                attachmentsLine(attachments.attachmentCountOf(listOf(step.id))),
            ),
            confirmLabel = stringResource(R.string.work_step_delete_confirm),
            onConfirm = viewModel::confirmDeleteStep,
            onDismissRequest = viewModel::dismissDeleteStep,
            destructive = true,
        )
    }
}

/** A null [count] is unknown; with no attachments there is no line. */
@Composable
private fun attachmentsLine(count: Int?): String? = when {
    count == null -> stringResource(R.string.work_attachments_delete_unknown)
    count > 0 -> pluralStringResource(R.plurals.work_delete_attachments, count, count)
    else -> null
}

@Composable
private fun SectionView(
    section: SectionRow,
    reordering: Boolean,
    reorderingSteps: Boolean,
    enabled: Boolean,
    canAddStep: Boolean,
    onMove: (MoveDirection) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onAddStep: () -> Unit,
    onToggleStepReordering: () -> Unit,
    onMoveStep: (stepId: String, direction: MoveDirection) -> Unit,
    onEditStep: (StepRow) -> Unit,
    onDeleteStep: (stepId: String) -> Unit,
    attachments: WorkAttachmentsState,
    attachmentsViewModel: WorkAttachmentsViewModel,
    thumbnails: ThumbnailLoader,
    onTakeStepPhoto: (stepId: String) -> Unit,
    onPickStepMedia: (stepId: String) -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = PitlaneTheme.glass.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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

        section.steps.forEach { step ->
            // The open menu follows its step when the order changes.
            key(step.id) {
                StepView(
                    step = step,
                    reordering = reorderingSteps,
                    enabled = enabled,
                    onMove = { onMoveStep(step.id, it) },
                    onEdit = { onEditStep(step) },
                    onDelete = { onDeleteStep(step.id) },
                    canAddAttachment = !attachments.preparing,
                    onTakePhoto = { onTakeStepPhoto(step.id) },
                    onPickMedia = { onPickStepMedia(step.id) },
                )
                attachments.steps[step.id]?.let { stepAttachments ->
                    StepAttachmentsView(
                        attachments = stepAttachments,
                        viewModel = attachmentsViewModel,
                        thumbnails = thumbnails,
                        enabled = enabled,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AddLink(
                text = stringResource(R.string.work_step_add),
                onClick = onAddStep,
                enabled = canAddStep,
            )
            if (section.canReorderSteps) {
                TextButton(
                    onClick = onToggleStepReordering,
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        stringResource(
                            if (reorderingSteps) {
                                R.string.work_step_reorder_done
                            } else {
                                R.string.work_step_reorder
                            },
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Number, title and notes, read together by the screen reader: a tap opens the edit panel. While
 * reordering, the arrows take the place of the menu.
 */
@Composable
private fun StepView(
    step: StepRow,
    reordering: Boolean,
    enabled: Boolean,
    onMove: (MoveDirection) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    canAddAttachment: Boolean,
    onTakePhoto: () -> Unit,
    onPickMedia: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider(color = PitlaneTheme.glass.divider)
    Row(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    enabled = enabled && !reordering,
                    onClickLabel = stringResource(R.string.work_step_edit),
                    role = Role.Button,
                    onClick = onEdit,
                )
                .heightIn(min = 48.dp)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.work_step_number, step.number),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(min = 24.dp),
            )
            // The thumbnails are outside this row: they have their own taps.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text = step.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                step.notes?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (reordering) {
            IconButton(onClick = { onMove(MoveDirection.Up) }, enabled = enabled && step.canMoveUp) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.work_step_move_up, step.title),
                )
            }
            IconButton(onClick = { onMove(MoveDirection.Down) }, enabled = enabled && step.canMoveDown) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.work_step_move_down, step.title),
                )
            }
        } else {
            Box {
                IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.work_step_options, step.title),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.work_step_edit)) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.work_attachments_take_photo)) },
                        enabled = canAddAttachment,
                        onClick = {
                            menuOpen = false
                            onTakePhoto()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.work_attachments_pick)) },
                        enabled = canAddAttachment,
                        onClick = {
                            menuOpen = false
                            onPickMedia()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.work_step_delete)) },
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

/** Imports, error and thumbnails of one step, indented under its title. */
@Composable
private fun StepAttachmentsView(
    attachments: StepAttachments,
    viewModel: WorkAttachmentsViewModel,
    thumbnails: ThumbnailLoader,
    enabled: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Width of the step number plus its spacing.
            .padding(start = 32.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.error?.let { BlockError(stringResource(errorRes(it))) }
        attachments.imports.forEach { row ->
            key(row.jobId) {
                ImportRowView(row = row, onDismiss = { viewModel.dismissImport(row.jobId) })
            }
        }
        AttachmentGrid(
            tiles = attachments.tiles,
            thumbnails = thumbnails,
            enabled = enabled,
            onOpen = viewModel::openAttachment,
            onDelete = { viewModel.askDelete(it.id) },
        )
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
