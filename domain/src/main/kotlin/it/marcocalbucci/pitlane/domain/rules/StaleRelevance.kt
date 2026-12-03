package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues

/** The "old data" warning matters only for quantities used by at least one open maintenance. */
object StaleRelevance {
    fun restrict(
        flags: StaleFlags,
        maintenances: List<MaintenanceWithDues>,
        usesHours: Boolean,
    ): StaleFlags {
        val used = maintenances
            .filter { it.maintenance.status == MaintenanceStatus.Open }
            .flatMap { entry -> entry.dues.map { it.unit } }
            .toSet()
        return StaleFlags(
            km = flags.km && DueUnit.Km in used,
            hours = flags.hours && usesHours && DueUnit.Hours in used,
        )
    }
}
