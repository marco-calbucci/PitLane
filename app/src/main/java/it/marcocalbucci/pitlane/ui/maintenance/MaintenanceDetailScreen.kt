package it.marcocalbucci.pitlane.ui.maintenance

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import java.util.Locale

/**
 * Read-only detail of one maintenance (secondary screen: back arrow, no bottom bar, no menu yet).
 * An open maintenance shows its state and every deadline with target, distance, warning and
 * repetition; a closed one (no overview) shows the deadlines without state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceDetailScreen(
    state: MaintenanceDetailState,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.maintenance_detail_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when (state) {
            MaintenanceDetailState.Loading -> Box(modifier = Modifier.fillMaxSize().padding(padding))

            MaintenanceDetailState.NotFound -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = stringResource(R.string.maintenance_detail_not_found_title),
                    message = stringResource(R.string.maintenance_detail_not_found_message),
                    icon = Icons.Filled.Info,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is MaintenanceDetailState.Loaded -> DetailContent(
                detail = state.detail,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }
}

@Composable
private fun DetailContent(detail: MaintenanceDetail, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val maintenance = detail.entry.maintenance
    val overview = detail.overview
    // Open: rows from the most to the least urgent, with their state. Closed: plain rows.
    val rows: List<Pair<MaintenanceDue, DueEvaluation?>> =
        overview?.dues?.map { it.due to it } ?: detail.entry.dues.map { it to null }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = maintenance.title, style = MaterialTheme.typography.headlineSmall)
            if (overview != null) {
                StatusBadge(status = overview.state.toBadge())
                Text(
                    text = dueLine(overview.leading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionTitle(stringResource(R.string.maintenance_section_dues))
        Column {
            rows.forEachIndexed { index, (due, evaluation) ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                DueRow(due = due, evaluation = evaluation, locale = locale)
            }
        }

        if (!maintenance.notes.isNullOrBlank()) {
            SectionTitle(stringResource(R.string.maintenance_detail_notes_title))
            Text(text = maintenance.notes.orEmpty(), style = MaterialTheme.typography.bodyLarge)
        }

        SectionTitle(stringResource(R.string.maintenance_detail_periodicity_title))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(
                    when (maintenance.periodicity) {
                        Periodicity.None -> R.string.maintenance_detail_not_periodic
                        Periodicity.Active -> R.string.maintenance_detail_periodic_active
                        Periodicity.Suspended -> R.string.maintenance_detail_periodic_suspended
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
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
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

/** One deadline: unit and state, target, distance (open only), warning and repetition (if any). */
@Composable
private fun DueRow(due: MaintenanceDue, evaluation: DueEvaluation?, locale: Locale) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    // One focus stop for the whole deadline, read as a single item by the screen reader.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(unitLabelRes(due.unit)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (evaluation != null) StatusBadge(status = evaluation.state.toBadge())
        }
        Text(text = targetText(due, locale), style = MaterialTheme.typography.bodyLarge)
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

@Composable
private fun targetText(due: MaintenanceDue, locale: Locale): String {
    val target = MaintenanceFormat.target(due, locale)
    return when (due.unit) {
        DueUnit.Date -> stringResource(R.string.maintenance_detail_target_date, target)
        DueUnit.Km -> stringResource(R.string.maintenance_detail_target_km, target)
        DueUnit.Hours -> stringResource(R.string.maintenance_detail_target_hours, target)
    }
}

@Composable
private fun warningText(due: MaintenanceDue, locale: Locale): String = when (due.unit) {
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
