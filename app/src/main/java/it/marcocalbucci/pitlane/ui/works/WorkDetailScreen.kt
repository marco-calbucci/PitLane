package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.currentLocale

/**
 * Detail of one work (secondary screen: back arrow, no bottom bar): title, quick status change,
 * folder, date, km, hours (only if the motorcycle uses them), notes and the [checklist],
 * [disassembly] and [attachments] sections, which are told whether they can be used. The menu ⋮ has
 * "Modifica", "Sposta", "Archivia" or "Ripristina" (whichever applies) and "Elimina"; an archived
 * work shows an "Archiviato" label. [onDeleted] is called once the work is gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkDetailScreen(
    state: WorkDetailState,
    usesHours: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onDeleted: () -> Unit,
    onStatusChange: (WorkStatus) -> Unit,
    checklist: @Composable (enabled: Boolean) -> Unit,
    disassembly: @Composable (enabled: Boolean) -> Unit,
    attachments: @Composable (enabled: Boolean) -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val loaded = state as? WorkDetailState.Loaded
    LaunchedEffect(state) {
        if (state == WorkDetailState.Deleted) onDeleted()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.work_detail_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    if (loaded != null) {
                        IconButton(onClick = { menuOpen = true }, enabled = loaded.canAct) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.work_action_edit)) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.work_action_move)) },
                                onClick = {
                                    menuOpen = false
                                    onMove()
                                },
                            )
                            when (loaded.archiveAction) {
                                ArchiveAction.Archive -> DropdownMenuItem(
                                    text = { Text(stringResource(R.string.work_action_archive)) },
                                    onClick = {
                                        menuOpen = false
                                        onArchive()
                                    },
                                )
                                ArchiveAction.Restore -> DropdownMenuItem(
                                    text = { Text(stringResource(R.string.work_action_restore)) },
                                    onClick = {
                                        menuOpen = false
                                        onRestore()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.work_action_delete)) },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (state) {
            WorkDetailState.Loading, WorkDetailState.Deleted ->
                Box(modifier = Modifier.fillMaxSize().padding(padding))

            WorkDetailState.NotFound -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = stringResource(R.string.work_detail_not_found_title),
                    message = stringResource(R.string.work_detail_not_found_message),
                    icon = Icons.Filled.Info,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is WorkDetailState.Loaded -> DetailContent(
                state = state,
                usesHours = usesHours,
                onStatusChange = onStatusChange,
                checklist = checklist,
                disassembly = disassembly,
                attachments = attachments,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }

    (loaded?.deletion as? WorkDeletion.Confirm)?.let { confirm ->
        DeleteConfirmation(
            confirm = confirm,
            onConfirm = onConfirmDelete,
            onDismissRequest = onDismissDelete,
        )
    }
}

@Composable
private fun DeleteConfirmation(
    confirm: WorkDeletion.Confirm,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val hidden = confirm.reopened.size - MAX_REOPENED_TITLES
    ConfirmSheet(
        title = stringResource(R.string.work_delete_title),
        message = workDeleteText(
            message = stringResource(R.string.work_delete_message, confirm.title),
            header = pluralStringResource(R.plurals.work_delete_reopened, confirm.reopened.size),
            periodicMark = stringResource(R.string.work_delete_periodic),
            others = pluralStringResource(R.plurals.work_delete_others, hidden, hidden),
            reopened = confirm.reopened,
            attachmentsLine = if (confirm.attachments > 0) {
                pluralStringResource(R.plurals.work_delete_attachments, confirm.attachments, confirm.attachments)
            } else {
                null
            },
        ),
        confirmLabel = stringResource(R.string.work_delete_confirm),
        onConfirm = onConfirm,
        onDismissRequest = onDismissRequest,
        destructive = true,
    )
}

@Composable
private fun DetailContent(
    state: WorkDetailState.Loaded,
    usesHours: Boolean,
    onStatusChange: (WorkStatus) -> Unit,
    checklist: @Composable (enabled: Boolean) -> Unit,
    disassembly: @Composable (enabled: Boolean) -> Unit,
    attachments: @Composable (enabled: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val work = state.detail.entry.work
    val rootName = stringResource(R.string.works_root)
    val path = (listOf(rootName) + state.detail.path.map { it.name }).joinToString(" › ")

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = work.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )

        if (state.archived) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = stringResource(R.string.work_detail_archived),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (state.archiveFailed) {
            Text(
                text = stringResource(R.string.work_detail_archive_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (state.deletion == WorkDeletion.Failed) {
            Text(
                text = stringResource(R.string.works_folder_error_delete_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Column {
            SectionTitle(stringResource(R.string.work_field_status))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkStatus.entries.forEach { status ->
                    FilterChip(
                        selected = work.status == status,
                        onClick = { onStatusChange(status) },
                        enabled = state.canAct,
                        label = { Text(stringResource(statusRes(status))) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            if (state.statusFailed) {
                Text(
                    text = stringResource(R.string.work_detail_status_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Field(label = stringResource(R.string.work_detail_folder), value = path)
        work.workDate?.let {
            Field(label = stringResource(R.string.work_detail_date), value = OdometerFormat.formatDate(it))
        }
        Field(
            label = stringResource(R.string.work_detail_km),
            value = stringResource(R.string.value_km, OdometerFormat.formatKm(work.kmM, locale)),
        )
        // Hours switched off stay saved but are not shown.
        if (usesHours) {
            Field(
                label = stringResource(R.string.work_detail_hours),
                value = work.hoursS
                    ?.let { stringResource(R.string.value_hours, OdometerFormat.formatHours(it, locale)) }
                    ?: "—",
            )
        }
        work.notes?.takeIf { it.isNotBlank() }?.let {
            Field(label = stringResource(R.string.work_detail_notes), value = it)
        }
        checklist(checklistEnabled(state.deletion))
        disassembly(disassemblyEnabled(state.deletion))
        attachments(!state.deletion.isBusy)
    }
}

/** A label and its value, read together by the screen reader. */
@Composable
private fun Field(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionTitle(label)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
