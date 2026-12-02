package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import kotlinx.coroutines.flow.Flow

/** Live motorcycles, ordered by creation. */
class ObserveMotorcycles(
    private val repository: MotorcycleRepository,
) {
    operator fun invoke(): Flow<List<Motorcycle>> = repository.observeAll()
}
