package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.SameDateChoice
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.rules.ReadingValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface SaveReadingResult {
    data class Saved(val reading: OdometerReading) : SaveReadingResult

    data class Invalid(val errors: List<ReadingError>) : SaveReadingResult

    data object MotorcycleNotFound : SaveReadingResult
}

/**
 * Saves a manual reading, validating it again. Confirmations (lower value, same date) are
 * decided by the caller from [CheckNewReading]: here only the final choice arrives.
 * [SameDateChoice.Overwrite] logically deletes every reading of that date and inserts the new
 * one in one transaction; [SameDateChoice.Add] just inserts.
 */
class SaveReading(
    private val motorcycles: MotorcycleRepository,
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        motorcycleId: String,
        input: ReadingInput,
        sameDate: SameDateChoice = SameDateChoice.Add,
    ): SaveReadingResult {
        val motorcycle = motorcycles.find(motorcycleId) ?: return SaveReadingResult.MotorcycleNotFound
        val valid = when (val result = ReadingValidator.validate(input, motorcycle.usesHours, time.today())) {
            is Validation.Invalid -> return SaveReadingResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val reading = OdometerReading(
            id = ids.newId(),
            motorcycleId = motorcycleId,
            readingDate = valid.readingDate,
            kmM = valid.kmM,
            hoursS = valid.hoursS,
            notes = valid.notes,
            source = ReadingSource.Manual,
            createdAt = time.now(),
        )
        when (sameDate) {
            SameDateChoice.Add -> odometer.insert(reading)
            SameDateChoice.Overwrite -> odometer.overwriteDate(reading)
        }
        return SaveReadingResult.Saved(reading)
    }
}
