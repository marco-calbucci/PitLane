package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.repository.ClosurePlan
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import java.time.Instant

/** The closure logic shared by [CloseMaintenance] and [CloseMaintenanceWithWork]. */

/**
 * The choice recorded in the history, or null when the maintenance asks and no answer was given.
 * One that does not ask keeps the periodicity, unless that is impossible and [keepPeriodicity] is
 * `false`.
 */
internal fun ClosurePreview.periodicityChoice(keepPeriodicity: Boolean?): PeriodicityChoice? = when {
    !periodic -> PeriodicityChoice.NotPeriodic
    !entry.maintenance.askKeepPeriodicity && (canKeep || keepPeriodicity != false) -> PeriodicityChoice.Kept
    keepPeriodicity == null -> null
    keepPeriodicity -> PeriodicityChoice.Kept
    else -> PeriodicityChoice.Suspended
}

/**
 * History row, renewal and manual reading of the closure, without a linked work. Call only when a
 * [PeriodicityChoice.Kept] choice is possible ([ClosurePreview.canKeep]).
 */
internal fun ClosurePreview.toPlan(
    choice: PeriodicityChoice,
    updateCounter: Boolean,
    ids: IdGenerator,
    now: Instant,
): ClosurePlan {
    val old = entry.maintenance
    val renewal = if (choice == PeriodicityChoice.Kept) {
        val newId = ids.newId()
        MaintenanceWithDues(
            maintenance = old.copy(
                id = newId,
                status = MaintenanceStatus.Open,
                periodicity = Periodicity.Active,
                createdAt = now,
            ),
            dues = next?.dues.orEmpty().map { it.toDue(ids.newId(), newId) },
        )
    } else {
        null
    }
    val history = HistoryEntry(
        id = ids.newId(),
        motorcycleId = old.motorcycleId,
        maintenanceId = old.id,
        title = old.title,
        closedOn = values.readingDate,
        kmM = values.kmM,
        hoursS = values.hoursS,
        periodicityChoice = choice,
        createdAt = now,
    )
    val reading = counterProposal?.takeIf { updateCounter }?.let {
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
    return ClosurePlan(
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
    )
}
