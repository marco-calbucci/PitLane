package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.Ride
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for rides and their GPS points. Only live rows are returned. A ride in status
 * `recording` is reachable only through [find], [findRecording] and the point reads: it never
 * appears in lists, statistics or backups, and at most one exists at any time.
 *
 * Contract for the implementation: as in [FolderRepository], the use cases check before calling,
 * but every write that returns a Boolean must repeat the checks inside its transaction and return
 * false, writing nothing, if they no longer hold.
 *
 * Motorcycle deleted while a ride is `recording` (deviation from the note of Step 4, confirmed):
 * in 7f `softDeleteCascade` of the motorcycle discards the `recording` ride physically (`ride_point`
 * first, then `ride`, in the same transaction) instead of keeping it. In 7c the recovery of a ride
 * whose motorcycle is not live offers only "Delete".
 */
interface RideRepository {
    /** Saved rides of the motorcycle, newest first (`started_at DESC, id DESC`). */
    fun observeSaved(motorcycleId: String): Flow<List<SavedRide>>

    /** Saved rides of the ride folder, newest first (`started_at DESC, id DESC`). */
    fun observeSavedByFolder(rideFolderId: String): Flow<List<SavedRide>>

    /** Saved rides of the favorite route, newest first (`started_at DESC, id DESC`). */
    fun observeSavedByFavorite(favoriteRouteId: String): Flow<List<SavedRide>>

    /** Returns null if the ride does not exist or is logically deleted. Recording rides included. */
    suspend fun find(id: String): Ride?

    /** The ride in progress, if any. */
    suspend fun findRecording(): RecordingRide?

    /**
     * Reference route of a favorite route, following `percorsi.md`: the first live saved ride of
     * the favorite by `started_at`, then by id. Null if the favorite has no live saved ride.
     */
    suspend fun findReferenceRide(favoriteRouteId: String): SavedRide?

    /** Every point of the ride, ordered by `seq`. */
    suspend fun listPoints(rideId: String): List<RidePoint>

    suspend fun countPoints(rideId: String): Int

    /** The point with the highest `seq`, or null if the ride has no points. */
    suspend fun lastPoint(rideId: String): RidePoint?

    /**
     * Inserts [ride] as `recording` ([RecordingRide.createdAt] is `created_at`, [now] is
     * `updated_at`). False if another ride is already recording, or if the motorcycle, the ride
     * folder (which must belong to the same motorcycle) or the favorite route are no longer live.
     */
    suspend fun startRecording(ride: RecordingRide, now: Instant): Boolean

    /** Adds [points] to the ride in one transaction. False if the ride is no longer `recording`. */
    suspend fun appendPoints(rideId: String, points: List<RidePoint>): Boolean

    /**
     * Discards the recording ride physically: `ride_point` first, then `ride`, in the same
     * transaction. False if the ride is no longer `recording`.
     */
    suspend fun discardRecording(rideId: String): Boolean

    /**
     * Turns the recording ride into a saved one, in one transaction. [outcome] is mandatory, with
     * no default. False, writing nothing, if the ride is no longer `recording`, has no points
     * (at least 1 is required), or [endedAt] is before its start.
     *
     * With [RideOdometerOutcome.Reading]: `reading.motorcycleId` must equal the motorcycle of the
     * ride and the ride must have `updateOdometer = true` (the schema allows a reading id only
     * then), otherwise false. The reading is inserted with [now] as `created_at` (the value
     * carried by the reading is ignored) and its id is stored in `odometer_reading_id`. With
     * [RideOdometerOutcome.Off] no reading is created.
     */
    suspend fun finishRecording(
        rideId: String,
        endedAt: Instant,
        summary: RideSummary,
        outcome: RideOdometerOutcome,
        now: Instant,
    ): Boolean

    /**
     * Stores the notes of a saved ride; the caller passes them already normalized with
     * `RideNotes.normalize`. False if the ride is gone or not saved.
     */
    suspend fun updateNotes(id: String, notes: String?, now: Instant): Boolean

    /**
     * Moves a saved ride to [rideFolderId]. False if the ride is gone or not saved, or if the folder
     * is no longer live or belongs to another motorcycle.
     */
    suspend fun moveToFolder(id: String, rideFolderId: String, now: Instant): Boolean

    /**
     * Sets ([favoriteRouteId] not null) or clears (null) the favorite of a saved ride; a ride
     * belongs to at most one favorite. False if the ride is gone or not saved, or if the favorite
     * is no longer live.
     */
    suspend fun setFavorite(id: String, favoriteRouteId: String?, now: Instant): Boolean

    /**
     * Logical deletion of a saved ride (points stay until the purge). It does NOT undo the
     * odometer reading created when the ride was finished: that reading stays. False if the ride is
     * gone or not saved.
     */
    suspend fun softDelete(id: String, now: Instant): Boolean
}
