package it.marcocalbucci.pitlane.ui.maintenance

import androidx.annotation.PluralsRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground
import java.util.Locale

/**
 * Detail of one maintenance (secondary screen: back arrow, no bottom bar), in the glass style. An
 * open maintenance shows its state and every deadline with target, distance, warning and
 * repetition, and has the button "Chiudi" and the menu ⋮ (Modifica, Elimina with confirmation). A
 * closed one (no overview) shows the deadlines without state; if its periodicity is suspended it
 * has the button "Riattiva" and the menu ⋮ (Rimuovi periodicità). The history closes the screen.
 * Hours are hidden when the motorcycle does not use them. [onDelete] deletes or removes the
 * periodicity, [onDeleted] is called once that is written. With [closureStarted] or
 * [reactivationStarted] a maintenance changed by that action is not drawn: the screen is about to
 * be left. [onOpenWork] opens the work linked to a closure of the history.
 */
@Composable
fun MaintenanceDetailScreen(
    state: MaintenanceDetailState,
    usesHours: Boolean,
    closureStarted: Boolean,
    onCloseMaintenance: () -> Unit,
    reactivationStarted: Boolean,
    onReactivate: () -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeleted: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    // The loaded maintenance, only if it can be edited and deleted.
    val open = (state as? MaintenanceDetailState.Loaded)
        ?.takeIf { it.detail.entry.maintenance.status == MaintenanceStatus.Open }
    // The loaded maintenance, only if it is a suspended periodic one.
    val suspended = (state as? MaintenanceDetailState.Loaded)
        ?.takeIf { it.detail.entry.maintenance.periodicity == Periodicity.Suspended }
    // Closing and suspending turns it into a suspended one while the screen is being left.
    val actionable = open ?: suspended?.takeUnless { closureStarted }

    LaunchedEffect(state == MaintenanceDetailState.Deleted) {
        if (state == MaintenanceDetailState.Deleted) onDeleted()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pitlaneBackground(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            DetailTopBar(
                onBack = onBack,
                showMenu = actionable != null,
                menuEnabled = actionable?.deleting == false,
                menuOpen = menuOpen,
                onMenuOpenChange = { menuOpen = it },
                canEdit = open != null,
                onEdit = onEdit,
                deleteLabelRes = if (open != null) {
                    R.string.maintenance_action_delete
                } else {
                    R.string.maintenance_action_remove_periodicity
                },
                onDelete = { confirmingDelete = true },
            )
            Box(modifier = Modifier.weight(1f)) {
                when (state) {
                    MaintenanceDetailState.Loading,
                    MaintenanceDetailState.Deleted -> Unit

                    MaintenanceDetailState.NotFound -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = stringResource(R.string.maintenance_detail_not_found_title),
                            message = stringResource(R.string.maintenance_detail_not_found_message),
                            icon = Icons.Filled.Info,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is MaintenanceDetailState.Loaded -> {
                        val maintenance = state.detail.entry.maintenance
                        val leaving = (closureStarted && maintenance.status == MaintenanceStatus.Closed) ||
                            (reactivationStarted && maintenance.periodicity == Periodicity.None)
                        if (!leaving) {
                            DetailContent(
                                detail = state.detail,
                                usesHours = usesHours,
                                deleteFailed = state.deleteFailed,
                                onOpenWork = onOpenWork,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
            if (actionable != null && !actionable.deleting) {
                DetailActionBar(
                    text = stringResource(
                        if (open != null) R.string.maintenance_action_close else R.string.maintenance_action_reactivate,
                    ),
                    icon = if (open != null) Icons.Filled.Check else Icons.Filled.Refresh,
                    onClick = if (open != null) onCloseMaintenance else onReactivate,
                )
            }
        }
    }

    if (confirmingDelete && actionable != null) {
        val removal = MaintenanceDeleteMessage.of(actionable.detail).onlyPeriodicity
        ConfirmSheet(
            title = stringResource(
                if (removal) R.string.maintenance_remove_periodicity_title else R.string.maintenance_delete_title,
            ),
            message = deleteMessageText(actionable.detail),
            confirmLabel = stringResource(
                if (removal) R.string.maintenance_remove_periodicity_confirm else R.string.maintenance_delete_confirm,
            ),
            onConfirm = {
                confirmingDelete = false
                onDelete()
            },
            onDismissRequest = { confirmingDelete = false },
            destructive = true,
        )
    }
}

/** Back button, screen title and, when there are actions, the round ⋮ button with its menu. */
@Composable
private fun DetailTopBar(
    onBack: () -> Unit,
    showMenu: Boolean,
    menuEnabled: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    canEdit: Boolean,
    onEdit: () -> Unit,
    deleteLabelRes: Int,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack,
        )
        Text(
            text = stringResource(R.string.maintenance_detail_screen_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (showMenu) {
            Box {
                RoundIconButton(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.cd_more_options),
                    onClick = { onMenuOpenChange(true) },
                    enabled = menuEnabled,
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                    if (canEdit) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.maintenance_action_edit)) },
                            onClick = {
                                onMenuOpenChange(false)
                                onEdit()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(deleteLabelRes)) },
                        onClick = {
                            onMenuOpenChange(false)
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

/** Main action of the detail, on a translucent bar above the navigation bar. */
@Composable
private fun DetailActionBar(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
    ) {
        HorizontalDivider(color = PitlaneTheme.glass.divider)
        PrimaryActionButton(
            text = text,
            icon = icon,
            onClick = onClick,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun deleteMessageText(detail: MaintenanceDetail): String {
    val message = MaintenanceDeleteMessage.of(detail)
    if (message.onlyPeriodicity) {
        return stringResource(R.string.maintenance_remove_periodicity_message, detail.entry.maintenance.title)
    }
    val base = stringResource(R.string.maintenance_delete_message, detail.entry.maintenance.title)
    val periodic = if (message.periodic) stringResource(R.string.maintenance_delete_message_periodic) else null
    val history = if (message.ownHistory) stringResource(R.string.maintenance_delete_message_history) else null
    return listOfNotNull(base, periodic, history).joinToString(" ")
}

@Composable
private fun DetailContent(
    detail: MaintenanceDetail,
    usesHours: Boolean,
    deleteFailed: Boolean,
    onOpenWork: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val glass = PitlaneTheme.glass
    val maintenance = detail.entry.maintenance
    val overview = detail.overview
    // Open: rows from the most to the least urgent, with their state. Closed: plain rows.
    val allRows: List<Pair<MaintenanceDue, DueEvaluation?>> =
        overview?.dues?.map { it.due to it } ?: detail.entry.dues.map { it to null }
    // Hours switched off: their rows stay saved but are not shown.
    val rows = allRows.filter { (due, _) -> usesHours || due.unit != DueUnit.Hours }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (deleteFailed) {
            Text(
                text = stringResource(
                    if (maintenance.periodicity == Periodicity.Suspended) {
                        R.string.maintenance_remove_periodicity_failed
                    } else {
                        R.string.maintenance_delete_failed
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        // Kicker, title, state and leading distance.
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.maintenance_detail_kicker).uppercase(),
                style = kickerStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = maintenance.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                ),
                modifier = Modifier.semantics { heading() },
            )
            if (overview != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatusBadge(status = overview.state.toBadge())
                    Text(
                        text = dueLine(overview.leading),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = toneFor(overview.state).content,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }

        GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                var first = true
                fun divider(): Boolean {
                    val wasFirst = first
                    first = false
                    return !wasFirst
                }

                if (rows.isNotEmpty()) {
                    if (divider()) HorizontalDivider(color = glass.divider)
                    DetailSection(
                        title = stringResource(R.string.maintenance_section_dues),
                        count = if (overview != null) {
                            pluralStringResource(R.plurals.maintenance_detail_dues_count, rows.size, rows.size)
                        } else {
                            null
                        },
                    ) {
                        rows.forEachIndexed { index, (due, evaluation) ->
                            if (index > 0) HorizontalDivider(color = glass.divider)
                            DueRow(due = due, evaluation = evaluation, locale = locale)
                        }
                    }
                }

                if (!maintenance.notes.isNullOrBlank()) {
                    if (divider()) HorizontalDivider(color = glass.divider)
                    DetailSection(title = stringResource(R.string.maintenance_detail_notes_title)) {
                        Text(text = maintenance.notes.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                    }
                }

                if (divider()) HorizontalDivider(color = glass.divider)
                DetailSection(title = stringResource(R.string.maintenance_detail_periodicity_title)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(
                                when (maintenance.periodicity) {
                                    Periodicity.None -> R.string.maintenance_detail_not_periodic
                                    Periodicity.Active -> R.string.maintenance_detail_periodic_active
                                    Periodicity.Suspended -> R.string.maintenance_detail_periodic_suspended
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        if (maintenance.periodicity == Periodicity.Active) {
                            Text(
                                text = stringResource(
                                    if (maintenance.askKeepPeriodicity) {
                                        R.string.maintenance_detail_keep_ask
                                    } else {
                                        R.string.maintenance_detail_keep_auto
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (detail.history.isNotEmpty()) {
                    if (divider()) HorizontalDivider(color = glass.divider)
                    DetailSection(title = stringResource(R.string.maintenance_tab_history)) {
                        Column {
                            detail.history.forEachIndexed { index, entry ->
                                if (index > 0) HorizontalDivider(color = glass.divider)
                                HistoryRow(entry = entry, usesHours = usesHours, onOpenWork = onOpenWork)
                            }
                        }
                    }
                }
            }
        }
        // Keeps the last block clear of the navigation bar when there is no action bar.
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

/** A block of the detail panel: a small uppercase title (with an optional count) and its content. */
@Composable
private fun DetailSection(
    title: String,
    modifier: Modifier = Modifier,
    count: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.uppercase(),
                style = kickerStyle(),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            if (count != null) {
                Text(
                    text = count.uppercase(),
                    style = kickerStyle(),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        content()
    }
}

/** One deadline: unit and state, target, distance (open only), warning and repetition (if any). */
@Composable
private fun DueRow(due: MaintenanceDue, evaluation: DueEvaluation?, locale: Locale) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    // One focus stop for the whole deadline, read as a single item by the screen reader.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(unitLabelRes(due.unit)),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
            )
            if (evaluation != null) StatusBadge(status = evaluation.state.toBadge())
        }
        Text(
            text = targetText(due, locale),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        )
        if (evaluation != null) {
            Text(text = dueLine(evaluation), style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
        Text(text = warningText(due, locale), style = MaterialTheme.typography.bodyMedium, color = secondary)
        intervalText(due, locale)?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
    }
}

private fun unitLabelRes(unit: DueUnit): Int = when (unit) {
    DueUnit.Date -> R.string.maintenance_due_date
    DueUnit.Km -> R.string.maintenance_due_km
    DueUnit.Hours -> R.string.maintenance_due_hours
}

/** "Ai 10 km", "Entro il 12-03-2027"… Shared with the list. */
@Composable
internal fun targetText(due: MaintenanceDue, locale: Locale): String {
    val target = MaintenanceFormat.target(due, locale)
    return when (due.unit) {
        DueUnit.Date -> stringResource(R.string.maintenance_detail_target_date, target)
        DueUnit.Km -> stringResource(R.string.maintenance_detail_target_km, target)
        DueUnit.Hours -> stringResource(R.string.maintenance_detail_target_hours, target)
    }
}

/** "Preavviso: 500 km"… Shared with the list. */
@Composable
internal fun warningText(due: MaintenanceDue, locale: Locale): String = when (due.unit) {
    DueUnit.Date -> quantityText(R.plurals.maintenance_detail_warning_days, due.warning)
    DueUnit.Km -> stringResource(R.string.maintenance_detail_warning_km, MaintenanceFormat.warning(due, locale))
    DueUnit.Hours -> stringResource(R.string.maintenance_detail_warning_hours, MaintenanceFormat.warning(due, locale))
}

/** Null when the unit is not repeated. */
@Composable
private fun intervalText(due: MaintenanceDue, locale: Locale): String? {
    val amount = due.intervalAmount ?: return null
    return when (due.unit) {
        DueUnit.Date -> when (due.intervalDateUnit) {
            IntervalDateUnit.Days -> quantityText(R.plurals.maintenance_detail_interval_days, amount)
            IntervalDateUnit.Months -> quantityText(R.plurals.maintenance_detail_interval_months, amount)
            IntervalDateUnit.Years -> quantityText(R.plurals.maintenance_detail_interval_years, amount)
            null -> null
        }
        DueUnit.Km -> stringResource(R.string.maintenance_detail_interval_km, MaintenanceFormat.interval(due, locale).orEmpty())
        DueUnit.Hours -> stringResource(R.string.maintenance_detail_interval_hours, MaintenanceFormat.interval(due, locale).orEmpty())
    }
}

@Composable
private fun quantityText(@PluralsRes id: Int, value: Long): String {
    val count = value.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    return pluralStringResource(id, count, count)
}
