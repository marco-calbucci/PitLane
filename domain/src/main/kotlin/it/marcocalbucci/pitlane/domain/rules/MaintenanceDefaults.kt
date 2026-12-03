package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.DueUnit

/** Default warnings: 30 days, 500 km, 5 hours (in days, meters, seconds). */
object MaintenanceDefaults {
    const val WARNING_DAYS = 30L
    const val WARNING_KM_M = 500_000L
    const val WARNING_HOURS_S = 18_000L

    fun warningFor(unit: DueUnit): Long = when (unit) {
        DueUnit.Date -> WARNING_DAYS
        DueUnit.Km -> WARNING_KM_M
        DueUnit.Hours -> WARNING_HOURS_S
    }
}
