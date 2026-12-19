package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.rules.RideSummaryCalculator
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import java.time.Instant
import java.time.LocalDate

sealed interface PrepareRideFinishResult {
    /**
     * Everything the end-of-ride screen needs. [proposal] is the GPS reading to offer (Add / Cancel)
     * or the reason why none is offered. If the user chooses Add, [FinishRideRecording] receives
     * `proposal.reading` as `acceptedReading` and checks it again before writing.
     */
    data class Ready(
        val ride: RecordingRide,
        val endedAt: Instant,
        val summary: RideSummary,
        val proposal: RideReadingProposal,
    ) : PrepareRideFinishResult

    /** The ride does not exist, is already saved, or stopped recording meanwhile. */
    data object NotRecording : PrepareRideFinishResult

    data object MotorcycleNotFound : PrepareRideFinishResult

    /** At least one point is required to save a ride. */
    data object NoPoints : PrepareRideFinishResult

    data object EndedBeforeStart : PrepareRideFinishResult
}

/**
 * Prepares the end of a ride: same checks and same summary as [FinishRideRecording], plus the
 * proposal of the GPS odometer reading ([ProposeRideReading]). Writes nothing.
 *
 * The odometer switch of the ride (`updateOdometer`) is the switch of the proposal: at 0 the outcome
 * is an explicit [RideReadingSkip.Disabled], and the history is not even read. The proposal is
 * only a snapshot: [FinishRideRecording] recomputes it right before writing.
 */
class PrepareRideFinish(
    private val motorcycles: MotorcycleRepository,
    private val rides: RideRepository,
    private val odometer: OdometerRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String, end: RideEnd): PrepareRideFinishResult =
        evaluateRideFinish(motorcycles, rides, odometer, rideId, end, time.now(), time.today()) { ids.newId() }
}

/**
 * The evaluation shared by [PrepareRideFinish] and [FinishRideRecording]: checks, in this order,
 * recording ride, live motorcycle, at least one point, end not before start; then the summary and
 * the reading proposal. [readingId] gives the id of the reading to propose. Writes nothing.
 */
internal suspend fun evaluateRideFinish(
    motorcycles: MotorcycleRepository,
    rides: RideRepository,
    odometer: OdometerRepository,
    rideId: String,
    end: RideEnd,
    now: Instant,
    today: LocalDate,
    readingId: () -> String,
): PrepareRideFinishResult {
    val ride = rides.find(rideId) as? RecordingRide ?: return PrepareRideFinishResult.NotRecording
    motorcycles.find(ride.motorcycleId) ?: return PrepareRideFinishResult.MotorcycleNotFound
    val points = rides.listPoints(rideId)
    if (points.isEmpty()) return PrepareRideFinishResult.NoPoints
    val endedAt = when (end) {
        RideEnd.Now -> now
        RideEnd.AtLastPoint -> ride.instantOf(points.last())
    }
    if (endedAt < ride.startedAt) return PrepareRideFinishResult.EndedBeforeStart
    val summary = RideSummaryCalculator.calculate(points)
    val history = if (ride.updateOdometer) odometer.history(ride.motorcycleId) else emptyList()
    val proposal = ProposeRideReading()(
        RideReadingInput(
            rideDate = ride.rideDate,
            distanceM = summary.distanceM,
            today = today,
            history = history,
            readingId = readingId(),
            createdAt = now,
            enabled = ride.updateOdometer,
        ),
    )
    return PrepareRideFinishResult.Ready(ride, endedAt, summary, proposal)
}
