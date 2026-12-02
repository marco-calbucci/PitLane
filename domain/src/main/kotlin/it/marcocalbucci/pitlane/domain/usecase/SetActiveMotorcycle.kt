package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository

/** Makes a motorcycle the active one. Returns false (and changes nothing) if it does not exist. */
class SetActiveMotorcycle(
    private val repository: MotorcycleRepository,
    private val preferences: LocalPreferences,
) {
    suspend operator fun invoke(id: String): Boolean {
        if (repository.find(id) == null) return false
        preferences.setActiveMotorcycleId(id)
        return true
    }
}
