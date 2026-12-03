package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.service.TimeProvider

enum class DeleteMaintenanceResult { Deleted, PeriodicityRemoved, NotFound, NotAllowed }

/**
 * Open maintenance: logical deletion. Suspended periodic: only its periodicity is removed, so the
 * history stays. Any other closed maintenance cannot be deleted.
 */
class DeleteMaintenance(
    private val maintenances: MaintenanceRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(maintenanceId: String): DeleteMaintenanceResult {
        val maintenance = maintenances.find(maintenanceId)?.maintenance
            ?: return DeleteMaintenanceResult.NotFound
        return when {
            maintenance.status == MaintenanceStatus.Open -> {
                maintenances.softDelete(maintenanceId, time.now())
                DeleteMaintenanceResult.Deleted
            }
            maintenance.periodicity == Periodicity.Suspended -> {
                maintenances.clearPeriodicity(maintenanceId, time.now())
                DeleteMaintenanceResult.PeriodicityRemoved
            }
            else -> DeleteMaintenanceResult.NotAllowed
        }
    }
}
