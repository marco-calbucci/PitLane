package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.currentLocale

/** What a history row says about its work. */
enum class HistoryWork { None, Linked, Deleted }

fun historyWorkOf(entry: HistoryEntry): HistoryWork = when {
    entry.workDeleted -> HistoryWork.Deleted
    entry.hadLinkedWork -> HistoryWork.Linked
    else -> HistoryWork.None
}

/** Hours of a row, null when it has none or the motorcycle does not use them. */
fun historyHoursOf(entry: HistoryEntry, usesHours: Boolean): Long? = entry.hoursS.takeIf { usesHours }

/**
 * One closure: title, date, km (and hours), what happened to the periodicity and to the work.
 * Not clickable. Shared by the Storico tab and the detail.
 */
@Composable
internal fun HistoryRow(entry: HistoryEntry, usesHours: Boolean, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val km = stringResource(R.string.value_km, OdometerFormat.formatKm(entry.kmM, locale))
    val hours = historyHoursOf(entry, usesHours)?.let {
        stringResource(R.string.value_hours, OdometerFormat.formatHours(it, locale))
    }

    // One focus stop for the whole closure.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = listOfNotNull(OdometerFormat.formatDate(entry.closedOn), km, hours).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
        when (entry.periodicityChoice) {
            PeriodicityChoice.Kept -> R.string.history_periodicity_kept
            PeriodicityChoice.Suspended -> R.string.history_periodicity_suspended
            PeriodicityChoice.NotPeriodic -> null
        }?.let {
            Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
        when (historyWorkOf(entry)) {
            HistoryWork.Linked -> R.string.history_work_linked
            HistoryWork.Deleted -> R.string.history_work_deleted
            HistoryWork.None -> null
        }?.let {
            Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
    }
}
