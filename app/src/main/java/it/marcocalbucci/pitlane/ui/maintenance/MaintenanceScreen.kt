package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.domain.rules.DueState
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.ui.components.BadgeStatus
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import java.util.Locale

/**
 * "Manutenzioni" section, list only (5c-1): open maintenances, most urgent first. Rows are not
 * clickable yet (detail comes in 5c-2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceScreen(
    motorcycleName: String,
    entries: List<MaintenanceListItem>,
    onOpenSelector: () -> Unit,
    onAdd: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { MotoTitle(name = motorcycleName, onClick = onOpenSelector) },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.maintenance_add),
                )
            }
        },
    ) { padding ->
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = stringResource(R.string.maintenance_empty_title),
                    message = stringResource(R.string.maintenance_empty_message),
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                items(entries, key = { it.entry.id }) { item ->
                    MaintenanceRow(item)
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun MaintenanceRow(item: MaintenanceListItem) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = item.entry.maintenance.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(status = item.overview.state.toBadge())
        }
        Text(
            text = dueLine(item.overview.leading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The leading deadline in words: "tra 800 km", "superati di 120 km", "scade oggi"… */
@Composable
private fun dueLine(leading: DueEvaluation?): String {
    if (leading == null) return stringResource(R.string.due_none)
    val amount = MaintenanceFormat.amount(leading, Locale.getDefault()) ?: return stringResource(R.string.due_none)
    val overdue = leading.state == DueState.Overdue
    return when (leading.due.unit) {
        DueUnit.Date -> when {
            leading.distance == 0L -> stringResource(R.string.due_date_today)
            overdue -> stringResource(R.string.due_date_overdue, amount)
            else -> stringResource(R.string.due_date_upcoming, amount)
        }
        DueUnit.Km -> if (overdue) {
            stringResource(R.string.due_km_overdue, amount)
        } else {
            stringResource(R.string.due_km_upcoming, amount)
        }
        DueUnit.Hours -> if (overdue) {
            stringResource(R.string.due_hours_overdue, amount)
        } else {
            stringResource(R.string.due_hours_upcoming, amount)
        }
    }
}

private fun DueState.toBadge(): BadgeStatus = when (this) {
    DueState.Overdue -> BadgeStatus.Overdue
    DueState.DueSoon -> BadgeStatus.DueSoon
    DueState.OnTime -> BadgeStatus.OnTime
    DueState.NotComputable -> BadgeStatus.NotComputable
}
