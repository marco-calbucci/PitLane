package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository

/**
 * Number of open maintenances of the motorcycle with a deadline in hours. Used by the motorcycle
 * detail to warn, without blocking, that those deadlines become not computable when the hours are
 * switched off.
 */
class CountOpenHoursDue(private val maintenances: MaintenanceRepository) {
    suspend operator fun invoke(motorcycleId: String): Int = maintenances.countOpenWithHoursDue(motorcycleId)
}
