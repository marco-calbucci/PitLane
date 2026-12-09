package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface CloseMaintenanceResult {
    /** [renewal] is the new open maintenance, if the periodicity was kept. */
    data class Closed(
        val history: HistoryEntry,
        val renewal: MaintenanceWithDues?,
        val skippedUnits: Set<DueUnit>,
        val reading: OdometerReading?,
    ) : CloseMaintenanceResult

    /** The check failed: [check] is never [ClosureCheckResult.Ready]. */
    data class Rejected(val check: ClosureCheckResult) : CloseMaintenanceResult

    /** The maintenance asks whether to keep the periodicity and no answer was given. */
    data object ChoiceRequired : CloseMaintenanceResult

    /** Keeping the periodicity would create a maintenance without deadlines. */
    data class NoNextDue(val skippedUnits: Set<DueUnit>) : CloseMaintenanceResult
}

/** Closes a maintenance without a work; see [CloseMaintenanceWithWork] for "Crea lavoro". */
class CloseMaintenance(
    private val check: CheckClosure,
    private val maintenances: MaintenanceRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    /**
     * A periodic maintenance that asks needs [keepPeriodicity]. One that does not ask keeps the
     * periodicity, unless that is impossible (no next deadline) and [keepPeriodicity] is `false`:
     * then it is suspended instead of ending in [CloseMaintenanceResult.NoNextDue].
     * [updateCounter] has effect only if the check proposes a reading.
     */
    suspend operator fun invoke(
        maintenanceId: String,
        input: ClosureInput,
        keepPeriodicity: Boolean? = null,
        updateCounter: Boolean = false,
    ): CloseMaintenanceResult {
        val preview = when (val result = check(maintenanceId, input)) {
            is ClosureCheckResult.Ready -> result.preview
            else -> return CloseMaintenanceResult.Rejected(result)
        }
        val choice = preview.periodicityChoice(keepPeriodicity)
            ?: return CloseMaintenanceResult.ChoiceRequired
        if (choice == PeriodicityChoice.Kept && !preview.canKeep) {
            return CloseMaintenanceResult.NoNextDue(preview.skippedUnits)
        }

        val plan = preview.toPlan(choice, updateCounter, ids, time.now())
        if (!maintenances.applyClosure(plan)) {
            return CloseMaintenanceResult.Rejected(ClosureCheckResult.NotOpen)
        }
        val skipped = if (plan.renewal != null) preview.skippedUnits else emptySet()
        return CloseMaintenanceResult.Closed(plan.history, plan.renewal, skipped, plan.reading)
    }
}
