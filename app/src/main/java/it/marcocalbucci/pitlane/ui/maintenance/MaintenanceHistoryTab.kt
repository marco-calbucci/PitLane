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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.ReadingDatePickerDialog
import java.time.LocalDate

/**
 * "Storico" tab: filters by maintenance (distinct titles) and period, then the closures, most
 * recent first. [state] is null while loading. [onOpenWork] opens the work linked to a closure.
 */
@Composable
fun MaintenanceHistoryTab(
    state: MaintenanceHistoryState?,
    usesHours: Boolean,
    today: LocalDate,
    onTitleChange: (String?) -> Unit,
    onFromChange: (LocalDate?) -> Unit,
    onToChange: (LocalDate?) -> Unit,
    onClearFilters: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    if (state == null) return
    if (!state.hasHistory) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                title = stringResource(R.string.history_empty_title),
                message = stringResource(R.string.history_empty_message),
                icon = Icons.Filled.Info,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "filters") {
            HistoryFilters(
                filter = state.filter,
                titles = state.titles,
                today = today,
                onTitleChange = onTitleChange,
                onFromChange = onFromChange,
                onToChange = onToChange,
                onClearFilters = onClearFilters,
            )
        }
        if (state.rows.isEmpty()) {
            item(key = "no-results") {
                Text(
                    text = stringResource(
                        if (state.filter.invalidPeriod) {
                            R.string.history_invalid_period
                        } else {
                            R.string.history_no_results
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (state.filter.invalidPeriod) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            items(state.rows, key = { it.id }) { entry ->
                HistoryRow(
                    entry = entry,
                    usesHours = usesHours,
                    onOpenWork = onOpenWork,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun HistoryFilters(
    filter: HistoryFilterState,
    titles: List<String>,
    today: LocalDate,
    onTitleChange: (String?) -> Unit,
    onFromChange: (LocalDate?) -> Unit,
    onToChange: (LocalDate?) -> Unit,
    onClearFilters: () -> Unit,
) {
    var titleMenuOpen by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            OutlinedButton(
                onClick = { titleMenuOpen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = filter.title ?: stringResource(R.string.history_filter_all),
                    modifier = Modifier.weight(1f),
                )
                Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = titleMenuOpen, onDismissRequest = { titleMenuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.history_filter_all)) },
                    onClick = {
                        titleMenuOpen = false
                        onTitleChange(null)
                    },
                )
                titles.forEach { title ->
                    DropdownMenuItem(
                        text = { Text(title) },
                        onClick = {
                            titleMenuOpen = false
                            onTitleChange(title)
                        },
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DateFilter(
                emptyLabel = R.string.history_filter_from_empty,
                valueLabel = R.string.history_filter_from,
                clearDescription = R.string.cd_clear_from,
                value = filter.from,
                today = today,
                onChange = onFromChange,
                modifier = Modifier.weight(1f),
            )
            DateFilter(
                emptyLabel = R.string.history_filter_to_empty,
                valueLabel = R.string.history_filter_to,
                clearDescription = R.string.cd_clear_to,
                value = filter.to,
                today = today,
                onChange = onToChange,
                modifier = Modifier.weight(1f),
            )
        }
        if (filter.isActive) {
            TextButton(onClick = onClearFilters, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.history_filter_clear))
            }
        }
    }
}

/** One bound of the period: a button that opens the date picker, plus a cross when it is set. */
@Composable
private fun DateFilter(
    emptyLabel: Int,
    valueLabel: Int,
    clearDescription: Int,
    value: LocalDate?,
    today: LocalDate,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            onClick = { picking = true },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
        ) {
            Text(
                if (value == null) {
                    stringResource(emptyLabel)
                } else {
                    stringResource(valueLabel, OdometerFormat.formatDate(value))
                },
            )
        }
        if (value != null) {
            IconButton(onClick = { onChange(null) }) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = stringResource(clearDescription))
            }
        }
    }

    if (picking) {
        // Closures are never in the future, so the picker of the readings fits.
        ReadingDatePickerDialog(
            selected = value ?: today,
            today = today,
            onConfirm = onChange,
            onDismiss = { picking = false },
        )
    }
}
