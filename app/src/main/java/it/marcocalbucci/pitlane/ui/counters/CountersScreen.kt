package it.marcocalbucci.pitlane.ui.counters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import java.time.LocalDate
import java.util.Locale

/**
 * Contatori: current km (and hours, if the motorcycle uses them), the full history of readings,
 * and a button to add a new one. The "old data" warnings are not here: they live in the Home,
 * restricted to the quantities used by an open maintenance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountersScreen(
    motorcycle: Motorcycle,
    state: CountersState,
    onOpenSelector: () -> Unit,
    onAddReading: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { MotoTitle(name = motorcycle.name, onClick = onOpenSelector) })
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddReading) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.counters_add_reading),
                )
            }
        },
    ) { padding ->
        when (state) {
            CountersState.Loading -> Box(modifier = Modifier.fillMaxSize().padding(padding))
            is CountersState.Loaded -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                // Room for the FAB under the last row.
                contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    CurrentCounters(
                        overview = state.overview,
                        usesHours = motorcycle.usesHours,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (state.history.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.counters_history),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                        )
                    }
                    items(state.history, key = { it.id }) { reading ->
                        HistoryRow(reading = reading, usesHours = motorcycle.usesHours)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(reading: OdometerReading, usesHours: Boolean) {
    val locale = currentLocale()
    val date = OdometerFormat.formatDate(reading.readingDate)
    val note = reading.notes
    val gpsLabel: (@Composable () -> Unit)? = if (reading.source == ReadingSource.Gps) {
        { Text(stringResource(R.string.reading_source_gps), style = MaterialTheme.typography.labelMedium) }
    } else {
        null
    }
    ListItem(
        headlineContent = { Text(readingValuesText(reading, usesHours, locale)) },
        supportingContent = { Text(if (note != null) "$date · $note" else date) },
        trailingContent = gpsLabel,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/**
 * Current km and hours with the date of their reading. Hours are shown only for a motorcycle that
 * uses them. Used by Contatori and by the Home; the "old data" warnings are [StaleWarnings].
 */
@Composable
internal fun CurrentCounters(
    overview: OdometerOverview,
    usesHours: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val km = overview.current.km
    val hours = if (usesHours) overview.current.hours else null
    val hoursS = hours?.hoursS
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (km == null) {
            Text(
                text = stringResource(R.string.counters_no_readings),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            CounterValue(
                value = stringResource(R.string.value_km, OdometerFormat.formatKm(km.kmM, locale)),
                updated = stringResource(R.string.counters_updated, OdometerFormat.formatDate(km.readingDate)),
            )
        }
        if (hours != null && hoursS != null) {
            CounterValue(
                value = stringResource(R.string.value_hours, OdometerFormat.formatHours(hoursS, locale)),
                updated = stringResource(R.string.counters_updated, OdometerFormat.formatDate(hours.readingDate)),
            )
        }
    }
}

/**
 * One discreet warning per "old" value of [overview] (the flags are already restricted by the
 * caller). Tapping a warning calls [onClick] (the new-reading panel). Nothing is drawn when no
 * value is old.
 */
@Composable
internal fun StaleWarnings(
    overview: OdometerOverview,
    usesHours: Boolean,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val km = overview.current.km
    val hours = if (usesHours) overview.current.hours else null
    val showKm = overview.stale.km && km != null
    val showHours = overview.stale.hours && hours != null
    if (!showKm && !showHours) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showKm && km != null) {
            WarningBanner(
                message = stringResource(
                    R.string.counters_stale_km,
                    OdometerFormat.daysBetween(km.readingDate, today).toInt(),
                ),
                onClick = onClick,
            )
        }
        if (showHours && hours != null) {
            WarningBanner(
                message = stringResource(
                    R.string.counters_stale_hours,
                    OdometerFormat.daysBetween(hours.readingDate, today).toInt(),
                ),
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun CounterValue(value: String, updated: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
        Text(
            text = updated,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "12.430 km" or "12.430 km · 214 h" (hours only when the motorcycle uses them and the reading has them). */
@Composable
internal fun readingValuesText(reading: OdometerReading, usesHours: Boolean, locale: Locale): String {
    val km = stringResource(R.string.value_km, OdometerFormat.formatKm(reading.kmM, locale))
    val hoursS = reading.hoursS
    if (!usesHours || hoursS == null) return km
    val hours = stringResource(R.string.value_hours, OdometerFormat.formatHours(hoursS, locale))
    return "$km · $hours"
}

/** The user's current locale, for number formatting. */
@Composable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales.get(0)
