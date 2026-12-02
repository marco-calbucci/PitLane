package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.rules.ReadingCheck
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.rules.ReadingValidator
import it.marcocalbucci.pitlane.domain.rules.ReadingWarnings
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface ReadingCheckResult {
    /** [input] is the normalized input to pass to [SaveReading]. */
    data class Ready(val input: ReadingInput, val warnings: ReadingWarnings) : ReadingCheckResult

    data class Invalid(val errors: List<ReadingError>) : ReadingCheckResult

    data object MotorcycleNotFound : ReadingCheckResult
}

/** Validates a new manual reading and computes its warnings (same date, lower value). Writes nothing. */
class CheckNewReading(
    private val motorcycles: MotorcycleRepository,
    private val odometer: OdometerRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(motorcycleId: String, input: ReadingInput): ReadingCheckResult {
        val motorcycle = motorcycles.find(motorcycleId) ?: return ReadingCheckResult.MotorcycleNotFound
        val valid = when (val result = ReadingValidator.validate(input, motorcycle.usesHours, time.today())) {
            is Validation.Invalid -> return ReadingCheckResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val history = odometer.history(motorcycleId)
        return ReadingCheckResult.Ready(valid, ReadingCheck.evaluate(valid, history))
    }
}
