package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.domain.rules.DueState
import it.marcocalbucci.pitlane.ui.components.BadgeStatus
import it.marcocalbucci.pitlane.ui.counters.currentLocale

/**
 * A deadline in words, shared by the list and the detail: "tra 800 km", "superati di 120 km",
 * "scade oggi"… Null (no deadline at all) or not computable: "Nessuna scadenza calcolabile".
 */
@Composable
internal fun dueLine(evaluation: DueEvaluation?): String {
    if (evaluation == null) return stringResource(R.string.due_none)
    val amount = MaintenanceFormat.amount(evaluation, currentLocale()) ?: return stringResource(R.string.due_none)
    val overdue = evaluation.state == DueState.Overdue
    return when (evaluation.due.unit) {
        DueUnit.Date -> when {
            evaluation.distance == 0L -> stringResource(R.string.due_date_today)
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

internal fun DueState.toBadge(): BadgeStatus = when (this) {
    DueState.Overdue -> BadgeStatus.Overdue
    DueState.DueSoon -> BadgeStatus.DueSoon
    DueState.OnTime -> BadgeStatus.OnTime
    DueState.NotComputable -> BadgeStatus.NotComputable
}
