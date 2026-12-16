package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.LinkedWork
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.currentLocale

/** Hours of a row, null when it has none or the motorcycle does not use them. */
fun historyHoursOf(entry: HistoryEntry, usesHours: Boolean): Long? = entry.hoursS.takeIf { usesHours }

/**
 * One closure: title, date, km (and hours), what happened to the periodicity and to the work.
 * Only "Lavoro collegato" is clickable: [onOpenWork] gets the id of the work. Shared by the Storico
 * tab and the detail.
 */
@Composable
internal fun HistoryRow(
    entry: HistoryEntry,
    usesHours: Boolean,
    onOpenWork: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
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
        when (val work = entry.linkedWork) {
            // A clickable child stays a focus stop of its own, apart from the merged row.
            is LinkedWork.Alive -> TextButton(
                onClick = { onOpenWork(work.workId) },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(stringResource(R.string.history_work_linked))
            }
            LinkedWork.Deleted -> Text(
                text = stringResource(R.string.history_work_deleted),
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
            )
            LinkedWork.None -> Unit
        }
    }
}
