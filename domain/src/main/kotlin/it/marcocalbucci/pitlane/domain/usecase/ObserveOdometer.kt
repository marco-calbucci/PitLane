package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.rules.StaleDataCheck
import it.marcocalbucci.pitlane.domain.rules.StaleFlags
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Current km/hours of a motorcycle and which of them are "old" (to show a discreet warning). */
data class OdometerOverview(
    val current: CurrentReadings,
    val stale: StaleFlags,
)

class ObserveOdometer(
    private val repository: OdometerRepository,
    private val time: TimeProvider,
) {
    /** "Today" is read when each value is emitted; the flow does not re-emit at midnight. */
    operator fun invoke(
        motorcycle: Motorcycle,
        staleThresholdDays: Long = StaleDataCheck.DEFAULT_THRESHOLD_DAYS,
    ): Flow<OdometerOverview> =
        repository.observeCurrent(motorcycle.id).map { current ->
            OdometerOverview(
                current = current,
                stale = StaleDataCheck.evaluate(current, motorcycle.usesHours, time.today(), staleThresholdDays),
            )
        }

    /** Full history in the official order. */
    fun history(motorcycleId: String): Flow<List<OdometerReading>> = repository.observeHistory(motorcycleId)
}
