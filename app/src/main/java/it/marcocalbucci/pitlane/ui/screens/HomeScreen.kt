package it.marcocalbucci.pitlane.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.ui.components.BigActionButton
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.counters.CurrentCounters
import it.marcocalbucci.pitlane.ui.counters.HomeState
import it.marcocalbucci.pitlane.ui.counters.StaleWarnings
import it.marcocalbucci.pitlane.ui.maintenance.HomeDues
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceRow
import it.marcocalbucci.pitlane.ui.moto.motorcycleSummary
import java.time.LocalDate

/**
 * Home: top bar with the moto selector and Settings, the summary of the active motorcycle, its
 * current km (and hours, if it uses them), the "old data" warnings (only for quantities used by an
 * open maintenance), the open maintenances (SCADUTE, IN SCADENZA, PROSSIME) and the shortcut that
 * opens the new-reading panel in the thumb zone. [state] is null until the first value arrives.
 * "Tutto in regola" shows when nothing is overdue or due soon; the PROSSIME stay below it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    motorcycle: Motorcycle,
    state: HomeState?,
    today: LocalDate,
    onOpenSelector: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateCounters: () -> Unit,
    onOpenMaintenance: (String) -> Unit,
) {
    val summary = motorcycleSummary(motorcycle)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { MotoTitle(name = motorcycle.name, onClick = onOpenSelector) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                        )
                    }
                },
            )
        },
    ) { padding ->
        // No horizontal padding on the column: the maintenance rows draw their own and span the width.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = motorcycle.name,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                if (summary != null) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (state != null) {
                    CurrentCounters(
                        overview = state.overview,
                        usesHours = motorcycle.usesHours,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    StaleWarnings(
                        overview = state.overview,
                        usesHours = motorcycle.usesHours,
                        today = today,
                        onClick = onUpdateCounters,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    HomeDuesContent(dues = state.dues, onOpen = onOpenMaintenance)
                }
            }
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                BigActionButton(
                    text = stringResource(R.string.counters_update_action),
                    onClick = onUpdateCounters,
                    icon = Icons.Filled.Speed,
                )
            }
        }
    }
}

/** "Tutto in regola" when nothing is overdue or due soon, then the three groups that are not empty. */
@Composable
private fun HomeDuesContent(dues: HomeDues, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (dues.allClear) {
            EmptyState(title = stringResource(R.string.empty_all_good))
        }
        DueSection(titleRes = R.string.home_section_overdue, items = dues.overdue, onOpen = onOpen)
        DueSection(titleRes = R.string.home_section_due_soon, items = dues.dueSoon, onOpen = onOpen)
        DueSection(titleRes = R.string.home_section_upcoming, items = dues.upcoming, onOpen = onOpen)
    }
}

/** One group of the Home: its heading and its rows; nothing at all when the group is empty. */
@Composable
private fun DueSection(
    @StringRes titleRes: Int,
    items: List<MaintenanceListItem>,
    onOpen: (String) -> Unit,
) {
    if (items.isEmpty()) return
    Column {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics { heading() },
        )
        items.forEach { item ->
            MaintenanceRow(item = item, onClick = { onOpen(item.entry.id) })
            HorizontalDivider()
        }
    }
}
