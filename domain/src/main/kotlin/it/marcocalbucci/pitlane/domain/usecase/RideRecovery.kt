package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import java.time.Instant

/** Why a ride left in `recording` can only be deleted. */
enum class DiscardOnlyReason {
    /** The motorcycle of the ride is no longer live. */
    MotorcycleNotAlive,

    /** The ride has no points, so it cannot be saved. */
    NoPoints,
}

/** What to offer for a ride left in `recording` (crash, dead battery, process killed). */
sealed interface RideRecovery {
    /** No ride is in progress. */
    data object NothingToRecover : RideRecovery

    /** The only offer is "Delete". */
    data class DiscardOnly(val ride: RecordingRide, val reason: DiscardOnlyReason) : RideRecovery

    /**
     * "Save" or "Delete". [endedAt] is the proposed end, `startedAt` plus the `tMs` of the last
     * point; saving it goes through `FinishRideRecording` with `RideEnd.AtLastPoint`.
     */
    data class SaveOrDiscard(val ride: RecordingRide, val pointCount: Int, val endedAt: Instant) : RideRecovery
}

/**
 * Decides what to offer for the ride in progress at app start. Writes nothing. A motorcycle that
 * is not live takes precedence over the lack of points.
 */
class CheckRideRecovery(
    private val motorcycles: MotorcycleRepository,
    private val rides: RideRepository,
) {
    suspend operator fun invoke(): RideRecovery {
        val ride = rides.findRecording() ?: return RideRecovery.NothingToRecover
        if (motorcycles.find(ride.motorcycleId) == null) {
            return RideRecovery.DiscardOnly(ride, DiscardOnlyReason.MotorcycleNotAlive)
        }
        val pointCount = rides.countPoints(ride.id)
        val last = rides.lastPoint(ride.id)
        if (pointCount == 0 || last == null) return RideRecovery.DiscardOnly(ride, DiscardOnlyReason.NoPoints)
        return RideRecovery.SaveOrDiscard(ride, pointCount, ride.instantOf(last))
    }
}
