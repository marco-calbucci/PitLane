package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.rules.MotorcycleError
import it.marcocalbucci.pitlane.domain.rules.MotorcycleValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.TimeProvider

/** Validates the new details of a motorcycle and saves them. Nothing is written on errors. */
class UpdateMotorcycle(
    private val repository: MotorcycleRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        id: String,
        details: MotorcycleDetails,
    ): Validation<Unit, MotorcycleError> {
        val valid = when (val result = MotorcycleValidator.validate(details, time.today().year)) {
            is Validation.Invalid -> return Validation.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        repository.update(id, valid, time.now())
        return Validation.Valid(Unit)
    }
}
