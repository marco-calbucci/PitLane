package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * A live GPS ride of one motorcycle, in one of two states: [RecordingRide] (being recorded, no
 * summary yet) or [SavedRide] (finished and saved, with its [RideSummary]). Only live rides are
 * exposed. Distances are in meters and durations in seconds (database units).
 *
 * A ride in progress is never listed, counted in statistics or exported in a backup.
 *
 * Motorcycle deleted while a ride is `recording` (deviation from the note of Step 4, confirmed for
 * Step 7): the cascade logical deletion of the motorcycle (7f) does not keep the `recording` ride;
 * it discards it physically (`ride_point` first, then `ride`, in the same transaction). Consequently
 * the recovery of a ride whose motorcycle is not live (7c) offers only "Delete".
 */
sealed interface Ride {
    val id: String
    val motorcycleId: String
    val rideFolderId: String
    val favoriteRouteId: String?
    val startedAt: Instant

    /** Calendar day of the ride (`ride_date`), computed by the caller from [startedAt]. */
    val rideDate: LocalDate

    /** Whether the end of the ride should produce an odometer reading (see [RideOdometerOutcome]). */
    val updateOdometer: Boolean
    val createdAt: Instant
}

/** A ride being recorded: no end and no summary yet. At most one exists at any time. */
data class RecordingRide(
    override val id: String,
    override val motorcycleId: String,
    override val rideFolderId: String,
    override val favoriteRouteId: String?,
    override val startedAt: Instant,
    override val rideDate: LocalDate,
    override val updateOdometer: Boolean,
    override val createdAt: Instant,
) : Ride

/**
 * A finished ride. [odometerReadingId] is the GPS reading created at the end of the ride, if any;
 * it can be set only when [updateOdometer] is true. The `require`s mirror the CHECKs of the schema.
 */
data class SavedRide(
    override val id: String,
    override val motorcycleId: String,
    override val rideFolderId: String,
    override val favoriteRouteId: String?,
    override val startedAt: Instant,
    override val rideDate: LocalDate,
    override val updateOdometer: Boolean,
    override val createdAt: Instant,
    val endedAt: Instant,
    val summary: RideSummary,
    val odometerReadingId: String?,
    val notes: String?,
) : Ride {
    init {
        require(endedAt >= startedAt) { "endedAt is before startedAt" }
        require(odometerReadingId == null || updateOdometer) { "odometer reading without updateOdometer" }
    }
}

/**
 * Summary of a saved ride. Distance and elevation gain in meters, durations in seconds, speed in
 * meters per second. The `require`s mirror the CHECKs of the schema and add `isFinite()` on the
 * speed.
 */
data class RideSummary(
    val distanceM: Long,
    val totalS: Long,
    val movingS: Long,
    val elevationGainM: Long,
    val pointCount: Int,
    val maxSpeedMps: Double,
) {
    init {
        require(distanceM >= 0) { "distanceM is negative" }
        require(totalS >= 0) { "totalS is negative" }
        require(movingS >= 0) { "movingS is negative" }
        require(elevationGainM >= 0) { "elevationGainM is negative" }
        require(pointCount >= 0) { "pointCount is negative" }
        require(movingS <= totalS) { "movingS is greater than totalS" }
        require(maxSpeedMps.isFinite() && maxSpeedMps >= 0.0) { "maxSpeedMps is negative or not finite" }
    }
}
