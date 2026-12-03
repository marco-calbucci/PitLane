package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import it.marcocalbucci.pitlane.domain.rules.NextDues
import it.marcocalbucci.pitlane.domain.rules.PeriodicityRules
import it.marcocalbucci.pitlane.domain.rules.ReadingCheck
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.rules.ReadingValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.TimeProvider

/** Data of the closure panel. [kmM] is nullable only to report a missing value. */
data class ClosureInput(
    val date: java.time.LocalDate,
    val kmM: Long?,
    val hoursS: Long? = null,
)

/** Reading the app offers to add. [lower] tells whether one of its values is below the current one. */
data class CounterProposal(
    val input: ReadingInput,
    val lower: LowerFlags,
)

data class ClosurePreview(
    val entry: MaintenanceWithDues,
    /** Validated closure values. */
    val values: ReadingInput,
    /** Next cycle if the periodicity is kept; null for a non periodic maintenance. */
    val next: NextDues?,
    val counterProposal: CounterProposal?,
) {
    val periodic: Boolean get() = next != null
    val mustAskKeep: Boolean get() = periodic && entry.maintenance.askKeepPeriodicity

    /** False = keeping the periodicity is impossible: suspend it, or enter the missing hours. */
    val canKeep: Boolean get() = next?.dues?.isNotEmpty() == true
    val skippedUnits: Set<DueUnit> get() = next?.skippedUnits.orEmpty()
}

sealed interface ClosureCheckResult {
    data class Ready(val preview: ClosurePreview) : ClosureCheckResult

    data class Invalid(val errors: List<ReadingError>) : ClosureCheckResult

    data object KmMissing : ClosureCheckResult

    data object MaintenanceNotFound : ClosureCheckResult

    data object MotorcycleNotFound : ClosureCheckResult

    data object NotOpen : ClosureCheckResult
}

/** Validates a closure and computes what it would do. Writes nothing. */
class CheckClosure(
    private val motorcycles: MotorcycleRepository,
    private val maintenances: MaintenanceRepository,
    private val odometer: OdometerRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(maintenanceId: String, input: ClosureInput): ClosureCheckResult {
        val entry = maintenances.find(maintenanceId) ?: return ClosureCheckResult.MaintenanceNotFound
        if (entry.maintenance.status != MaintenanceStatus.Open) return ClosureCheckResult.NotOpen
        val motorcycle = motorcycles.find(entry.maintenance.motorcycleId)
            ?: return ClosureCheckResult.MotorcycleNotFound
        val kmM = input.kmM ?: return ClosureCheckResult.KmMissing
        val values = when (
            val result = ReadingValidator.validate(
                ReadingInput(input.date, kmM, input.hoursS),
                motorcycle.usesHours,
                time.today(),
            )
        ) {
            is Validation.Invalid -> return ClosureCheckResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val next = if (entry.maintenance.periodicity == Periodicity.Active) {
            PeriodicityRules.afterClosure(
                entry.dues,
                values.readingDate,
                values.kmM,
                values.hoursS,
                motorcycle.usesHours,
            )
        } else {
            null
        }
        val history = odometer.history(motorcycle.id)
        return ClosureCheckResult.Ready(ClosurePreview(entry, values, next, proposal(values, history)))
    }

    /**
     * Proposed with no readings at all, or when km or hours are greater than the current ones and
     * the closure date is not before the date of that reading, or when the closure gives the first
     * hours of the motorcycle (no hours reading yet) and the closure date is not before the date of
     * the current km reading. A lower km is still flagged in [CounterProposal.lower].
     */
    private fun proposal(
        values: ReadingInput,
        history: List<it.marcocalbucci.pitlane.domain.model.OdometerReading>,
    ): CounterProposal? {
        val current = CurrentReadings.from(history)
        val km = current.km
        val higherKm = km != null && values.readingDate >= km.readingDate && values.kmM > km.kmM
        val hours = current.hours
        val currentHoursS = hours?.hoursS
        val newHoursS = values.hoursS
        val higherHours = hours != null && currentHoursS != null && newHoursS != null &&
            values.readingDate >= hours.readingDate && newHoursS > currentHoursS
        val firstHours = newHoursS != null && currentHoursS == null &&
            (km == null || values.readingDate >= km.readingDate)
        if (current != CurrentReadings.Empty && !higherKm && !higherHours && !firstHours) return null
        return CounterProposal(values, ReadingCheck.evaluate(values, history).lowerOnAdd)
    }
}
