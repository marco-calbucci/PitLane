package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.rules.DueState
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem

/**
 * The open maintenances of the Home, in three groups (decision 13):
 * - [overdue] and [dueSoon]: all of them, in the order of the input (most urgent first);
 * - [upcoming]: at most [UPCOMING_LIMIT]: the ones "nei tempi" first, then the not computable ones
 *   ("—"), so with many "nei tempi" the not computable ones are left out.
 * "Tutto in regola" ([allClear]) holds when nothing is overdue or due soon, even if there are
 * upcoming ones (they stay below) or no maintenance at all.
 */
data class HomeDues(
    val overdue: List<MaintenanceListItem>,
    val dueSoon: List<MaintenanceListItem>,
    val upcoming: List<MaintenanceListItem>,
) {
    val allClear: Boolean get() = overdue.isEmpty() && dueSoon.isEmpty()

    companion object {
        const val UPCOMING_LIMIT = 3

        /** [items] are the open maintenances, already sorted by urgency (`ObserveMaintenances.open`). */
        fun from(items: List<MaintenanceListItem>, upcomingLimit: Int = UPCOMING_LIMIT): HomeDues =
            HomeDues(
                overdue = items.filter { it.overview.state == DueState.Overdue },
                dueSoon = items.filter { it.overview.state == DueState.DueSoon },
                upcoming = (
                    items.filter { it.overview.state == DueState.OnTime } +
                        items.filter { it.overview.state == DueState.NotComputable }
                    ).take(upcomingLimit),
            )
    }
}
