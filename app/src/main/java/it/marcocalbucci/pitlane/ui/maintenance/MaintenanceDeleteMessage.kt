package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail

/** Which sentences the delete confirmation adds to the base one. Pure: the texts are in strings.xml. */
data class MaintenanceDeleteMessage(
    /** The periodicity stops: no next deadline will be created. */
    val periodic: Boolean,
    /**
     * Some history rows belong to this maintenance and are deleted with it. Rows shown only because
     * they have the same title (previous cycles) stay, so they do not count.
     */
    val ownHistory: Boolean,
) {
    companion object {
        fun of(detail: MaintenanceDetail) = MaintenanceDeleteMessage(
            periodic = detail.entry.maintenance.periodicity == Periodicity.Active,
            ownHistory = detail.history.any { it.maintenanceId == detail.entry.id },
        )
    }
}
