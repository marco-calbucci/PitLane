package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.FavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.RideFolderRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.rules.RideSummaryCalculator
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import java.time.Instant

/** The instant of [point], whose `tMs` counts milliseconds from the start of the ride. */
internal fun RecordingRide.instantOf(point: RidePoint): Instant = startedAt.plusMillis(point.tMs)

sealed interface StartRideResult {
    data class Started(val ride: RecordingRide) : StartRideResult

    /** A ride is already being recorded: at most one exists at any time. */
    data class AlreadyRecording(val ride: RecordingRide) : StartRideResult

    data object MotorcycleNotFound : StartRideResult

    /** The folder is not live or belongs to another motorcycle, or the motorcycle has no system folder. */
    data object RideFolderNotFound : StartRideResult

    data object FavoriteRouteNotFound : StartRideResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : StartRideResult
}

/**
 * Starts the recording of a ride. Checks, in this order: no ride already recording, motorcycle
 * live, ride folder live and of the same motorcycle ([rideFolderId] null means the system folder of
 * the motorcycle), favorite route live (if given). `rideDate` is today and `startedAt` is now.
 * [updateOdometer] is only stored on the ride: finishing never creates a reading yet.
 */
class StartRideRecording(
    private val motorcycles: MotorcycleRepository,
    private val rideFolders: RideFolderRepository,
    private val favorites: FavoriteRouteRepository,
    private val rides: RideRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(
        motorcycleId: String,
        rideFolderId: String? = null,
        favoriteRouteId: String? = null,
        updateOdometer: Boolean,
    ): StartRideResult {
        rides.findRecording()?.let { return StartRideResult.AlreadyRecording(it) }
        motorcycles.find(motorcycleId) ?: return StartRideResult.MotorcycleNotFound
        val folder = if (rideFolderId == null) {
            rideFolders.listAll(motorcycleId).firstOrNull { it.isSystem }
        } else {
            rideFolders.find(rideFolderId)
        }
        if (folder == null || folder.motorcycleId != motorcycleId) return StartRideResult.RideFolderNotFound
        if (favoriteRouteId != null && favorites.find(favoriteRouteId) == null) {
            return StartRideResult.FavoriteRouteNotFound
        }
        val now = time.now()
        val ride = RecordingRide(
            id = ids.newId(),
            motorcycleId = motorcycleId,
            rideFolderId = folder.id,
            favoriteRouteId = favoriteRouteId,
            startedAt = now,
            rideDate = time.today(),
            updateOdometer = updateOdometer,
            createdAt = now,
        )
        return if (rides.startRecording(ride, now)) StartRideResult.Started(ride) else StartRideResult.Rejected
    }
}

sealed interface AppendRidePointsResult {
    data class Appended(val count: Int) : AppendRidePointsResult

    /** The batch is empty: nothing is read or written. */
    data object NothingToAppend : AppendRidePointsResult

    /** The ride does not exist, is already saved, or stopped recording before the write. */
    data object NotRecording : AppendRidePointsResult

    /** `seq` is not strictly increasing in the batch, or does not follow the last stored point. */
    data object InvalidSequence : AppendRidePointsResult
}

/**
 * Appends a batch of points to the recording ride. `seq` must be strictly increasing inside the
 * batch and greater than the `seq` of the last stored point, if any. Writes nothing on failure.
 */
class AppendRidePoints(private val rides: RideRepository) {
    suspend operator fun invoke(rideId: String, points: List<RidePoint>): AppendRidePointsResult {
        if (points.isEmpty()) return AppendRidePointsResult.NothingToAppend
        if (rides.find(rideId) !is RecordingRide) return AppendRidePointsResult.NotRecording
        val increasing = points.zipWithNext().all { (previous, next) -> previous.seq < next.seq }
        val last = rides.lastPoint(rideId)
        if (!increasing || (last != null && points.first().seq <= last.seq)) {
            return AppendRidePointsResult.InvalidSequence
        }
        return if (rides.appendPoints(rideId, points)) {
            AppendRidePointsResult.Appended(points.size)
        } else {
            AppendRidePointsResult.NotRecording
        }
    }
}

sealed interface DiscardRideResult {
    data object Discarded : DiscardRideResult

    /** The ride does not exist, is already saved, or stopped recording before the write. */
    data object NotRecording : DiscardRideResult
}

/**
 * Discards the recording ride and its points. Allowed even when the motorcycle is no longer live:
 * it is the only thing the recovery offers in that case.
 */
class DiscardRideRecording(private val rides: RideRepository) {
    suspend operator fun invoke(rideId: String): DiscardRideResult {
        if (rides.find(rideId) !is RecordingRide) return DiscardRideResult.NotRecording
        return if (rides.discardRecording(rideId)) DiscardRideResult.Discarded else DiscardRideResult.NotRecording
    }
}

/** Where a ride ends: at the moment of the call, or at its last recorded point (recovery). */
sealed interface RideEnd {
    data object Now : RideEnd

    data object AtLastPoint : RideEnd
}

sealed interface FinishRideResult {
    data class Saved(val ride: SavedRide) : FinishRideResult

    /** The ride does not exist, is already saved, or stopped recording before the write. */
    data object NotRecording : FinishRideResult

    data object MotorcycleNotFound : FinishRideResult

    /** At least one point is required to save a ride. */
    data object NoPoints : FinishRideResult

    data object EndedBeforeStart : FinishRideResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : FinishRideResult
}

/**
 * Turns the recording ride into a saved one. The summary comes from [RideSummaryCalculator] over
 * every stored point. The odometer outcome is always [RideOdometerOutcome.Off] for now.
 * [RideEnd.AtLastPoint] ends the ride at `startedAt` plus the `tMs` of its last point.
 */
class FinishRideRecording(
    private val motorcycles: MotorcycleRepository,
    private val rides: RideRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String, end: RideEnd): FinishRideResult {
        val ride = rides.find(rideId) as? RecordingRide ?: return FinishRideResult.NotRecording
        motorcycles.find(ride.motorcycleId) ?: return FinishRideResult.MotorcycleNotFound
        val points = rides.listPoints(rideId)
        if (points.isEmpty()) return FinishRideResult.NoPoints
        val now = time.now()
        val endedAt = when (end) {
            RideEnd.Now -> now
            RideEnd.AtLastPoint -> ride.instantOf(points.last())
        }
        if (endedAt < ride.startedAt) return FinishRideResult.EndedBeforeStart
        val summary = RideSummaryCalculator.calculate(points)
        if (!rides.finishRecording(rideId, endedAt, summary, RideOdometerOutcome.Off, now)) {
            return FinishRideResult.Rejected
        }
        return FinishRideResult.Saved(
            SavedRide(
                id = ride.id,
                motorcycleId = ride.motorcycleId,
                rideFolderId = ride.rideFolderId,
                favoriteRouteId = ride.favoriteRouteId,
                startedAt = ride.startedAt,
                rideDate = ride.rideDate,
                updateOdometer = ride.updateOdometer,
                createdAt = ride.createdAt,
                endedAt = endedAt,
                summary = summary,
                odometerReadingId = null,
                notes = null,
            ),
        )
    }
}
