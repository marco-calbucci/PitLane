package it.marcocalbucci.pitlane.gps

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RidePoint

/**
 * One fix coming from the GPS, in the units of Android's `Location`: [timeMs] is the UTC time of the
 * fix in milliseconds since the epoch, [speedMps] and [accuracyM] are null when the fix has none.
 */
data class GpsSample(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val altitudeM: Double?,
    val speedMps: Double?,
    val accuracyM: Double?,
)

/**
 * The in-memory state of the ride being recorded: its numbering and its [RidePointBuffer]. It turns
 * samples into [RidePoint]s with `seq` and `tMs` (milliseconds since the start of the ride). Pure
 * code, not thread-safe: [RideRecordingController] serializes the access.
 *
 * `tMs` is never negative and never decreases, even if the clock of a fix is a little behind the
 * start of the ride or behind the previous fix. A sample with an impossible latitude or longitude is
 * dropped and does not use a `seq`; an altitude, speed or accuracy that is not valid becomes null.
 * [firstSeq] is 0 for a new ride; a recovered ride would continue from the last stored `seq` plus one.
 */
class RideRecordingSession(
    val ride: RecordingRide,
    private val buffer: RidePointBuffer = RidePointBuffer(),
    firstSeq: Int = 0,
) {
    private val startedAtMs = ride.startedAt.toEpochMilli()
    private var nextSeq = firstSeq
    private var lastTMs = 0L

    val rideId: String get() = ride.id
    val motorcycleId: String get() = ride.motorcycleId

    /** Points waiting to be written. */
    val pendingCount: Int get() = buffer.size

    /** Adds the sample to the buffer. False if it was dropped. */
    fun accept(sample: GpsSample, nowMs: Long): Boolean {
        val lat = sample.lat
        val lon = sample.lon
        if (!lat.isFinite() || lat < -90.0 || lat > 90.0) return false
        if (!lon.isFinite() || lon < -180.0 || lon > 180.0) return false
        val tMs = maxOf(sample.timeMs - startedAtMs, lastTMs, 0L)
        val point = RidePoint(
            seq = nextSeq,
            tMs = tMs,
            lat = lat,
            lon = lon,
            altitudeM = sample.altitudeM?.takeIf { it.isFinite() },
            speedMps = sample.speedMps?.takeIf { it.isFinite() && it >= 0.0 },
            accuracyM = sample.accuracyM?.takeIf { it.isFinite() && it >= 0.0 },
        )
        nextSeq++
        lastTMs = tMs
        buffer.add(point, nowMs)
        return true
    }

    fun isFlushDue(nowMs: Long): Boolean = buffer.isDue(nowMs)

    /** Empties the buffer and returns the points to write, in order. */
    fun takeBatch(): List<RidePoint> = buffer.drain()

    /** Puts back a batch that could not be written, right after [takeBatch]. */
    fun requeue(batch: List<RidePoint>) = buffer.requeue(batch)
}
