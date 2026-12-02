package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.service.TimeProvider

/**
 * Logically deletes a motorcycle and all its children (one transaction in the repository).
 * If it was the active one, the first remaining motorcycle becomes active, or none if it was the last.
 */
class DeleteMotorcycle(
    private val repository: MotorcycleRepository,
    private val preferences: LocalPreferences,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(id: String) {
        repository.softDeleteCascade(id, time.now())
        if (preferences.activeMotorcycleId.value == id) {
            preferences.setActiveMotorcycleId(repository.listAll().firstOrNull()?.id)
        }
    }
}
