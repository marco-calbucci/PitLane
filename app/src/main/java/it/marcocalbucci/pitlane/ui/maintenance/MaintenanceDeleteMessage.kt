package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail

/**
 * What the confirmation of the menu has to say, for "Elimina" and for "Rimuovi periodicità".
 * Pure: the texts are in strings.xml.
 */
data class MaintenanceDeleteMessage(
    /** The periodicity stops: no next deadline will be created. */
    val periodic: Boolean,
    /**
     * Some history rows belong to this maintenance and are deleted with it. Rows shown only because
     * they have the same title (previous cycles) stay, so they do not count.
     */
    val ownHistory: Boolean,
    /** Suspended periodic: only the periodicity is removed, the history stays. */
    val onlyPeriodicity: Boolean = false,
) {
    companion object {
        fun of(detail: MaintenanceDetail): MaintenanceDeleteMessage {
            val periodicity = detail.entry.maintenance.periodicity
            val onlyPeriodicity = periodicity == Periodicity.Suspended
            return MaintenanceDeleteMessage(
                periodic = periodicity == Periodicity.Active,
                ownHistory = !onlyPeriodicity && detail.history.any { it.maintenanceId == detail.entry.id },
                onlyPeriodicity = onlyPeriodicity,
            )
        }
    }
}
