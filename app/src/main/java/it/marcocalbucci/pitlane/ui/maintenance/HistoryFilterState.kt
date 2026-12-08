package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.rules.MaintenanceTitle
import it.marcocalbucci.pitlane.domain.usecase.HistoryFilter
import java.time.LocalDate

/** Filters chosen in the Storico tab. Null fields do not filter; the rows are filtered by the domain. */
data class HistoryFilterState(
    val title: String? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
) {
    /** "Dal" after "Al": no row can match, and the tab says why. */
    val invalidPeriod: Boolean get() = from != null && to != null && from.isAfter(to)

    val isActive: Boolean get() = title != null || from != null || to != null

    fun toFilter(): HistoryFilter = HistoryFilter(maintenanceTitle = title, from = from, to = to)

    companion object {
        /**
         * One entry for each normalized title, in alphabetical order, written as in the most recent
         * closure.
         */
        fun titlesOf(rows: List<HistoryEntry>): List<String> = rows
            .sortedWith(HistoryEntry.OfficialOrder)
            .distinctBy { MaintenanceTitle.normalize(it.title) }
            .map { it.title.trim() }
            .sortedBy { MaintenanceTitle.normalize(it) }
    }
}
