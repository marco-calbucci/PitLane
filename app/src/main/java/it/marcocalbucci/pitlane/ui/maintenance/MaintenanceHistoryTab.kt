package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.ReadingDatePickerDialog
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import java.time.LocalDate

/**
 * "Storico" tab: filters by maintenance (distinct titles) and period, then the closures, most
 * recent first, in one glass section. [state] is null while loading. [onOpenWork] opens the work
 * linked to a closure. It is a plain column (not lazy): the page of [MaintenanceScreen] scrolls.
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
        GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
            EmptyState(
                title = stringResource(R.string.history_empty_title),
                message = stringResource(R.string.history_empty_message),
                icon = Icons.Filled.Info,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val glass = PitlaneTheme.glass
    GlassSection(
        kicker = stringResource(R.string.maintenance_section_recorded),
        title = stringResource(R.string.maintenance_tab_history),
        count = pluralStringResource(R.plurals.maintenance_history_count, state.rows.size, state.rows.size),
    ) {
        HistoryFilters(
            filter = state.filter,
            titles = state.titles,
            today = today,
            onTitleChange = onTitleChange,
            onFromChange = onFromChange,
            onToChange = onToChange,
            onClearFilters = onClearFilters,
        )
        if (state.rows.isEmpty()) {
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
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            )
        } else {
            Column {
                state.rows.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = glass.divider)
                    HistoryRow(
                        entry = entry,
                        usesHours = usesHours,
                        onOpenWork = onOpenWork,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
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

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            FilterField(
                text = filter.title ?: stringResource(R.string.history_filter_all),
                onClick = { titleMenuOpen = true },
                modifier = Modifier.fillMaxWidth(),
                trailing = {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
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
                Text(
                    text = stringResource(R.string.history_filter_clear),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** A filter shown as a field: outline, radius 16 (concentric with the section), one line of text. */
@Composable
private fun FilterField(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .pitlaneClickable(onClick = onClick, shape = shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/** One bound of the period: a field that opens the date picker, plus a cross when it is set. */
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
        FilterField(
            text = if (value == null) {
                stringResource(emptyLabel)
            } else {
                stringResource(valueLabel, OdometerFormat.formatDate(value))
            },
            onClick = { picking = true },
            modifier = Modifier.weight(1f),
        )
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
