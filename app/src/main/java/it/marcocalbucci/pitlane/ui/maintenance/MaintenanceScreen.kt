package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.StatusBadge

private const val TAB_TODO = 0
private const val TAB_HISTORY = 1

/**
 * "Manutenzioni" section with the tabs "Da fare" and "Storico" ([history]). "Da fare" lists the
 * open maintenances, most urgent first, then the expandable suspended periodic ones. A row opens
 * the detail ([onOpen] gets the maintenance id). [state] is null while loading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceScreen(
    motorcycleName: String,
    state: MaintenanceListState?,
    onOpenSelector: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    history: @Composable () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(TAB_TODO) }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { MotoTitle(name = motorcycleName, onClick = onOpenSelector) },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == TAB_TODO,
                        onClick = { tab = TAB_TODO },
                        text = { Text(stringResource(R.string.maintenance_tab_todo)) },
                    )
                    Tab(
                        selected = tab == TAB_HISTORY,
                        onClick = { tab = TAB_HISTORY },
                        text = { Text(stringResource(R.string.maintenance_tab_history)) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == TAB_TODO) {
                FloatingActionButton(onClick = onAdd) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.maintenance_add),
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (tab == TAB_HISTORY) {
                history()
            } else if (state != null) {
                TodoTab(state = state, onOpen = onOpen)
            }
        }
    }
}

@Composable
private fun TodoTab(state: MaintenanceListState, onOpen: (String) -> Unit) {
    var suspendedExpanded by rememberSaveable { mutableStateOf(false) }

    if (state.open.isEmpty() && state.suspended.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyOpenList()
        }
        return
    }
    // The bottom space keeps the last rows clear of the floating button.
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
        if (state.open.isEmpty()) {
            item(key = "empty") { EmptyOpenList() }
        } else {
            items(state.open, key = { it.entry.id }) { item ->
                MaintenanceRow(item = item, onClick = { onOpen(item.entry.id) })
                HorizontalDivider()
            }
        }
        if (state.suspended.isNotEmpty()) {
            item(key = "suspended-header") {
                SuspendedHeader(
                    count = state.suspended.size,
                    expanded = suspendedExpanded,
                    onToggle = { suspendedExpanded = !suspendedExpanded },
                )
            }
            if (suspendedExpanded) {
                items(state.suspended, key = { it.id }) { entry ->
                    SuspendedRow(entry = entry, onClick = { onOpen(entry.id) })
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun EmptyOpenList() {
    EmptyState(
        title = stringResource(R.string.maintenance_empty_title),
        message = stringResource(R.string.maintenance_empty_message),
    )
}

@Composable
private fun SuspendedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val description = stringResource(if (expanded) R.string.cd_expanded else R.string.cd_collapsed)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .semantics { stateDescription = description }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.maintenance_suspended_header, count),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
        )
    }
}

@Composable
private fun SuspendedRow(entry: MaintenanceWithDues, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.maintenance_open_detail), onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = entry.maintenance.title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.maintenance_detail_periodic_suspended),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One open maintenance: title, state badge and the leading deadline. Shared by the list and the Home. */
@Composable
internal fun MaintenanceRow(item: MaintenanceListItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.maintenance_open_detail), onClick = onClick)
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
