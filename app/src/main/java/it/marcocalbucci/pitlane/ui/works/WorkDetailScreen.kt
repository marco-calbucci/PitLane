package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.maintenance.PageHeading
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

/** Font scale above which the three states stack instead of sitting side by side. */
private const val STACK_FONT_SCALE = 1.3f

/**
 * Detail of one work (secondary screen: back arrow, no bottom bar): title, quick status change,
 * folder, date, km, hours (only if the motorcycle uses them), notes and the [checklist] and
 * [disassembly] sections, which are told whether they can be used, then the link to the attachments
 * screen ([onOpenAttachments], also the main action at the bottom). The menu ⋮ has
 * "Modifica", "Sposta", "Archivia" or "Ripristina" (whichever applies) and "Elimina"; an archived
 * work shows an "Archiviato" label. [onDeleted] is called once the work is gone.
 */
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
    motorcycleName: String,
    scrollState: ScrollState,
    attachmentCount: Int?,
    onOpenAttachments: () -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val loaded = state as? WorkDetailState.Loaded
    LaunchedEffect(state) {
        if (state == WorkDetailState.Deleted) onDeleted()
    }

    Scaffold(
        modifier = Modifier.pitlaneBackground(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (loaded != null) {
                WorkActionBar(
                    text = stringResource(R.string.work_ui_open_attachments),
                    icon = Icons.Filled.AttachFile,
                    onClick = onOpenAttachments,
                )
            }
        },
        topBar = {
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RoundActionButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    onClick = onBack,
                )
                Text(
                    text = stringResource(R.string.work_detail_screen_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                if (loaded != null) {
                    Box {
                        RoundActionButton(
                            icon = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            onClick = { menuOpen = true },
                            enabled = loaded.canAct,
                        )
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
                }
            }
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
                motorcycleName = motorcycleName,
                scrollState = scrollState,
                attachmentCount = attachmentCount,
                onOpenAttachments = onOpenAttachments,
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
    motorcycleName: String,
    scrollState: ScrollState,
    attachmentCount: Int?,
    onOpenAttachments: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val work = state.detail.entry.work
    val rootName = stringResource(R.string.works_root)
    val path = (listOf(rootName) + state.detail.path.map { it.name }).joinToString(" › ")

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeading(
            kicker = stringResource(R.string.works_page_kicker, motorcycleName),
            title = work.title,
            subtitle = stringResource(R.string.work_detail_subtitle),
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

        WorksSection(
            kicker = stringResource(R.string.work_detail_status_kicker),
            title = stringResource(R.string.work_field_status),
            count = stringResource(statusRes(work.status)),
        ) {
            StatusSelector(
                selected = work.status,
                enabled = state.canAct,
                onSelect = onStatusChange,
            )
            if (state.statusFailed) {
                Text(
                    text = stringResource(R.string.work_detail_status_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        WorksSection(
            kicker = stringResource(R.string.work_detail_info_kicker),
            title = stringResource(R.string.work_detail_info_title),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WorkField(label = stringResource(R.string.work_detail_folder), value = path)
                work.workDate?.let {
                    WorkField(label = stringResource(R.string.work_detail_date), value = OdometerFormat.formatDate(it))
                }
                HorizontalDivider(color = PitlaneTheme.glass.divider)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WorkField(
                        label = stringResource(R.string.work_detail_km),
                        value = stringResource(R.string.value_km, OdometerFormat.formatKm(work.kmM, locale)),
                        modifier = Modifier.weight(1f),
                    )
                    // Hours switched off stay saved but are not shown.
                    if (usesHours) {
                        WorkField(
                            label = stringResource(R.string.work_detail_hours),
                            value = work.hoursS
                                ?.let { stringResource(R.string.value_hours, OdometerFormat.formatHours(it, locale)) }
                                ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                work.notes?.takeIf { it.isNotBlank() }?.let {
                    WorkField(label = stringResource(R.string.work_detail_notes), value = it)
                }
            }
        }
        checklist(checklistEnabled(state.deletion))
        disassembly(disassemblyEnabled(state.deletion))
        AttachmentsLink(count = attachmentCount, onClick = onOpenAttachments)
    }
}

/** Glass row that opens the attachments screen of the work. */
@Composable
private fun AttachmentsLink(count: Int?, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val tileShape = RoundedCornerShape(12.dp)
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
        onClickLabel = stringResource(R.string.work_ui_open_attachments),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(tileShape)
                    .background(primary.copy(alpha = 0.1f))
                    .border(1.dp, primary.copy(alpha = 0.2f), tileShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = Icons.Filled.AttachFile, contentDescription = null, tint = primary)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.work_attachments_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = if (count != null && count > 0) {
                        pluralStringResource(R.plurals.work_ui_file_count, count, count)
                    } else {
                        stringResource(R.string.work_ui_attachments_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A label and its value, read together by the screen reader. */
@Composable
internal fun WorkField(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

/** The three states side by side; in a column with a large system font. */
@Composable
private fun StatusSelector(
    selected: WorkStatus,
    enabled: Boolean,
    onSelect: (WorkStatus) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val container = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(PitlaneTheme.glass.surfaceStart)
        .border(1.dp, colors.outlineVariant, shape)
        .padding(4.dp)
        .selectableGroup()
    val segment: @Composable (WorkStatus, Modifier) -> Unit = { status, modifier ->
        val isSelected = status == selected
        // Concentric with the container: 16 - 4.
        val segmentShape = RoundedCornerShape(12.dp)
        val textColor = when {
            !isSelected -> colors.onSurfaceVariant
            status == WorkStatus.Done -> colors.tertiary
            else -> colors.onSurface
        }
        Box(
            modifier = modifier
                .heightIn(min = 48.dp)
                .clip(segmentShape)
                .background(if (isSelected) colors.surfaceContainerLowest else Color.Transparent)
                .border(1.dp, if (isSelected) colors.outlineVariant else Color.Transparent, segmentShape)
                .selectable(
                    selected = isSelected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = { onSelect(status) },
                )
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(statusRes(status)),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = textColor.copy(alpha = if (enabled) 1f else 0.38f),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    if (LocalDensity.current.fontScale > STACK_FONT_SCALE) {
        Column(modifier = container, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            WorkStatus.entries.forEach { segment(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(modifier = container, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WorkStatus.entries.forEach { segment(it, Modifier.weight(1f)) }
        }
    }
}
