package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.ReactivationPlan
import it.marcocalbucci.pitlane.domain.rules.NextDues
import it.marcocalbucci.pitlane.domain.rules.PeriodicityRules
import it.marcocalbucci.pitlane.domain.rules.ReactivationMode
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface ReactivationCheckResult {
    data class Ready(val entry: MaintenanceWithDues, val next: NextDues) : ReactivationCheckResult

    /** Every repeated unit is skipped: nothing can be created. */
    data class NoComputableDue(val skippedUnits: Set<DueUnit>) : ReactivationCheckResult

    data object MaintenanceNotFound : ReactivationCheckResult

    data object MotorcycleNotFound : ReactivationCheckResult

    data object NotSuspended : ReactivationCheckResult
}

sealed interface ReactivationResult {
    data class Reactivated(val entry: MaintenanceWithDues, val skippedUnits: Set<DueUnit>) : ReactivationResult

    /** The check failed: [check] is never [ReactivationCheckResult.Ready]. */
    data class Rejected(val check: ReactivationCheckResult) : ReactivationResult
}

class ReactivateMaintenance(
    private val motorcycles: MotorcycleRepository,
    private val maintenances: MaintenanceRepository,
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    /** What a reactivation would create, with the skipped units. Writes nothing. */
    suspend fun check(maintenanceId: String, mode: ReactivationMode): ReactivationCheckResult {
        val entry = maintenances.find(maintenanceId) ?: return ReactivationCheckResult.MaintenanceNotFound
        if (entry.maintenance.periodicity != Periodicity.Suspended) return ReactivationCheckResult.NotSuspended
        val motorcycle = motorcycles.find(entry.maintenance.motorcycleId)
            ?: return ReactivationCheckResult.MotorcycleNotFound
        val next = PeriodicityRules.onReactivation(
            entry.dues,
            mode,
            time.today(),
            CurrentReadings.from(odometer.history(motorcycle.id)),
            motorcycle.usesHours,
        )
        return if (next.dues.isEmpty()) {
            ReactivationCheckResult.NoComputableDue(next.skippedUnits)
        } else {
            ReactivationCheckResult.Ready(entry, next)
        }
    }

    suspend operator fun invoke(maintenanceId: String, mode: ReactivationMode): ReactivationResult {
        val ready = when (val result = check(maintenanceId, mode)) {
            is ReactivationCheckResult.Ready -> result
            else -> return ReactivationResult.Rejected(result)
        }
        val now = time.now()
        val newId = ids.newId()
        val reactivated = MaintenanceWithDues(
            maintenance = ready.entry.maintenance.copy(
                id = newId,
                status = MaintenanceStatus.Open,
                periodicity = Periodicity.Active,
                createdAt = now,
            ),
            dues = ready.next.dues.map { it.toDue(ids.newId(), newId) },
        )
        val applied = maintenances.applyReactivation(ReactivationPlan(maintenanceId, reactivated, now))
        if (!applied) return ReactivationResult.Rejected(ReactivationCheckResult.NotSuspended)
        return ReactivationResult.Reactivated(reactivated, ready.next.skippedUnits)
    }
}
