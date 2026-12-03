package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.repository.ClosurePlan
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
        val old = preview.entry.maintenance
        val choice = when {
            !preview.periodic -> PeriodicityChoice.NotPeriodic
            !old.askKeepPeriodicity && (preview.canKeep || keepPeriodicity != false) -> PeriodicityChoice.Kept
            keepPeriodicity == null -> return CloseMaintenanceResult.ChoiceRequired
            keepPeriodicity -> PeriodicityChoice.Kept
            else -> PeriodicityChoice.Suspended
        }
        if (choice == PeriodicityChoice.Kept && !preview.canKeep) {
            return CloseMaintenanceResult.NoNextDue(preview.skippedUnits)
        }

        val now = time.now()
        val renewal = if (choice == PeriodicityChoice.Kept) {
            val newId = ids.newId()
            MaintenanceWithDues(
                maintenance = old.copy(
                    id = newId,
                    status = MaintenanceStatus.Open,
                    periodicity = Periodicity.Active,
                    createdAt = now,
                ),
                dues = preview.next?.dues.orEmpty().map { it.toDue(ids.newId(), newId) },
            )
        } else {
            null
        }
        val history = HistoryEntry(
            id = ids.newId(),
            motorcycleId = old.motorcycleId,
            maintenanceId = old.id,
            title = old.title,
            closedOn = preview.values.readingDate,
            kmM = preview.values.kmM,
            hoursS = preview.values.hoursS,
            periodicityChoice = choice,
            createdAt = now,
        )
        val reading = preview.counterProposal?.takeIf { updateCounter }?.let {
            OdometerReading(
                id = ids.newId(),
                motorcycleId = old.motorcycleId,
                readingDate = it.input.readingDate,
                kmM = it.input.kmM,
                hoursS = it.input.hoursS,
                notes = null,
                source = ReadingSource.Manual,
                createdAt = now,
            )
        }
        val applied = maintenances.applyClosure(
            ClosurePlan(
                maintenanceId = old.id,
                closedPeriodicity = if (choice == PeriodicityChoice.Suspended) {
                    Periodicity.Suspended
                } else {
                    Periodicity.None
                },
                history = history,
                renewal = renewal,
                reading = reading,
                now = now,
            ),
        )
        if (!applied) return CloseMaintenanceResult.Rejected(ClosureCheckResult.NotOpen)
        val skipped = if (renewal != null) preview.skippedUnits else emptySet()
        return CloseMaintenanceResult.Closed(history, renewal, skipped, reading)
    }
}
