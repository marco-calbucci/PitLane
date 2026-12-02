package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.NewMotorcycle
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.rules.MotorcycleError
import it.marcocalbucci.pitlane.domain.rules.MotorcycleValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

/**
 * Validates and creates a motorcycle with its two system folders (one transaction in the
 * repository). The new motorcycle becomes the active one. Returns the new id, or the errors.
 */
class CreateMotorcycle(
    private val repository: MotorcycleRepository,
    private val preferences: LocalPreferences,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        details: MotorcycleDetails,
        folderNames: SystemFolderNames,
    ): Validation<String, MotorcycleError> {
        val valid = when (val result = MotorcycleValidator.validate(details, time.today().year)) {
            is Validation.Invalid -> return Validation.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val newMotorcycle = NewMotorcycle(
            id = ids.newId(),
            details = valid,
            maintenanceFolderId = ids.newId(),
            ridesFolderId = ids.newId(),
            folderNames = folderNames,
            createdAt = time.now(),
        )
        repository.createWithSystemFolders(newMotorcycle)
        preferences.setActiveMotorcycleId(newMotorcycle.id)
        return Validation.Valid(newMotorcycle.id)
    }
}
