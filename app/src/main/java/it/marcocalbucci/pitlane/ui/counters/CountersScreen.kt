package it.marcocalbucci.pitlane.ui.counters

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.components.staggeredEntrance
import it.marcocalbucci.pitlane.ui.maintenance.AddFab
import it.marcocalbucci.pitlane.ui.maintenance.PageHeading
import it.marcocalbucci.pitlane.ui.maintenance.VehicleRow
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Contatori in the glass style: active motorcycle, heading, the dark card with the current km (and
 * hours, if the motorcycle uses them), then one glass row per reading and the "+" button. The "old
 * data" warnings are not here: they live in the Home, restricted to the quantities used by an open
 * maintenance.
 */
@Composable
fun CountersScreen(
    motorcycle: Motorcycle,
    state: CountersState,
    onOpenSelector: () -> Unit,
    onAddReading: () -> Unit,
) {
    // Saved with the navigation state: the entrance is not replayed when the user returns here.
    val entered = rememberSaveable { mutableStateOf(false) }
    val loaded = state as? CountersState.Loaded
    LaunchedEffect(loaded != null) {
        if (loaded != null) {
            delay(900)
            entered.value = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pitlaneBackground(),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            // The bottom space keeps the last row clear of the floating button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    VehicleRow(name = motorcycle.name, onClick = onOpenSelector)
                    PageHeading(
                        kicker = stringResource(R.string.counters_page_kicker),
                        title = stringResource(R.string.nav_counters),
                        subtitle = stringResource(R.string.counters_page_subtitle),
                    )
                }
            }
            if (loaded != null) {
                item(key = "current") {
                    CurrentCounters(
                        overview = loaded.overview,
                        usesHours = motorcycle.usesHours,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .staggeredEntrance(0, entered.value),
                    )
                }
                if (loaded.history.isNotEmpty()) {
                    item(key = "history-heading") {
                        HistoryHeading(
                            count = loaded.history.size,
                            modifier = Modifier
                                .padding(top = 16.dp)
                                .staggeredEntrance(1, entered.value),
                        )
                    }
                    items(loaded.history, key = { it.id }) { reading ->
                        HistoryRow(
                            reading = reading,
                            usesHours = motorcycle.usesHours,
                            modifier = Modifier.staggeredEntrance(2, entered.value),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            AddFab(onClick = onAddReading, label = stringResource(R.string.counters_add_reading))
        }
    }
}

/** Kicker, "Storico" and the number of readings. */
@Composable
private fun HistoryHeading(count: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.counters_history_kicker).uppercase(),
                style = kickerStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.counters_history),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = pluralStringResource(R.plurals.counters_reading_count, count, count).uppercase(),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** One reading: values, date and note, with the "GPS" label when it comes from a ride. */
@Composable
private fun HistoryRow(reading: OdometerReading, usesHours: Boolean, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val date = OdometerFormat.formatDate(reading.readingDate)
    val note = reading.notes
    GlassSurface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Values, date and label are read together by the screen reader.
                .semantics(mergeDescendants = true) {}
                .heightIn(min = 72.dp)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = readingValuesText(reading, usesHours, locale),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Text(
                    text = if (note != null) "$date · $note" else date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (reading.source == ReadingSource.Gps) {
                val primary = MaterialTheme.colorScheme.primary
                val shape = RoundedCornerShape(8.dp)
                Text(
                    text = stringResource(R.string.reading_source_gps),
                    style = kickerStyle(),
                    color = primary,
                    modifier = Modifier
                        .clip(shape)
                        .background(primary.copy(alpha = 0.1f))
                        .border(1.dp, primary.copy(alpha = 0.2f), shape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Dark card, as in the Home, with the current km and hours and the date of their reading. Hours are
 * shown only for a motorcycle that uses them. The "old data" warnings are [StaleWarnings].
 */
@Composable
internal fun CurrentCounters(
    overview: OdometerOverview,
    usesHours: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val glass = PitlaneTheme.glass
    val km = overview.current.km
    val hours = if (usesHours) overview.current.hours else null
    val hoursS = hours?.hoursS
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(glass.night)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(glass.nightGlow, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.55f),
                        radius = size.width * 0.6f,
                    ),
                )
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.counters_current_kicker).uppercase(),
            style = kickerStyle(),
            color = glass.onNightMuted,
        )
        if (km == null) {
            Text(
                text = stringResource(R.string.counters_no_readings),
                style = MaterialTheme.typography.bodyLarge,
                color = glass.onNight,
            )
        } else {
            CounterValue(
                value = stringResource(R.string.value_km, OdometerFormat.formatKm(km.kmM, locale)),
                updated = stringResource(R.string.counters_updated, OdometerFormat.formatDate(km.readingDate)),
            )
        }
        if (hours != null && hoursS != null) {
            HorizontalDivider(color = glass.nightLine)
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

/** A big value on the dark card, with the date of its reading. */
@Composable
private fun CounterValue(value: String, updated: String) {
    val glass = PitlaneTheme.glass
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = glass.onNight,
        )
        Text(
            text = updated,
            style = MaterialTheme.typography.bodyMedium,
            color = glass.onNightMuted,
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
