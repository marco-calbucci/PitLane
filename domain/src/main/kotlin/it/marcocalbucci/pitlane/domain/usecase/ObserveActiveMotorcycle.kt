package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The active motorcycle: the one saved in the local preferences, or the first one if the
 * preference is empty or points to a motorcycle that no longer exists. Null if there are none.
 * It never writes: the preference is changed only by [SetActiveMotorcycle] and the other use cases.
 */
class ObserveActiveMotorcycle(
    private val repository: MotorcycleRepository,
    private val preferences: LocalPreferences,
) {
    operator fun invoke(): Flow<Motorcycle?> =
        combine(repository.observeAll(), preferences.activeMotorcycleId) { all, activeId ->
            all.firstOrNull { it.id == activeId } ?: all.firstOrNull()
        }.distinctUntilChanged()
}
