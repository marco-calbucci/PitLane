package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure computation of a [RideSummary] from the [RidePoint]s of a ride (meters, seconds, m/s;
 * `tMs` in milliseconds).
 *
 * Rules:
 * - Points are sorted by `seq` (stable sort), so an unordered input gives the same result.
 * - `pointCount` is the number of points received, including the discarded ones.
 * - `totalS` is `(last.tMs - first.tMs) / 1000`, integer division (truncated). It is `0` with fewer
 *   than 2 points, with equal `tMs`, or when the last `tMs` is before the first. It uses every point,
 *   whatever its accuracy.
 * - Accuracy filter: a point is *good* when `accuracyM` is null (unknown) or `<=` [MAX_ACCURACY_M]
 *   (`0.0` included). Distance, moving time, elevation gain and maximum speed use only good
 *   points: the others are removed and the survivors are linked to each other.
 * - Segment: two consecutive good points with `dtMs = b.tMs - a.tMs > 0` (otherwise the segment is
 *   ignored: duplicates, non-monotonic time). Its length is the Haversine distance, its derived
 *   speed is `distance / dtS` with `dtS = dtMs / 1000.0`. A segment faster than
 *   [MAX_PLAUSIBLE_SPEED_MPS] is a GPS jump and is ignored.
 * - `distanceM` and `movingS` count only segments with derived speed `>=` [MOVING_MIN_SPEED_MPS]:
 *   standing still adds neither distance nor time. The distance is rounded to the nearest meter;
 *   `movingS` is the sum in milliseconds truncated to seconds and never above `totalS`.
 * - `elevationGainM`: over the good points with a non-null `altitudeM` (nulls skipped), a reference
 *   altitude follows the lowest value reached; each rise of at least [ELEVATION_THRESHOLD_M] from the
 *   reference is added to the gain and becomes the new reference. Descents and noise below the
 *   threshold add nothing. Rounded to the nearest meter.
 * - `maxSpeedMps`: for each good point the candidate is `speedMps` if present, otherwise the derived
 *   speed of the incoming segment. Candidates above [MAX_PLAUSIBLE_SPEED_MPS] are discarded (there is
 *   no fallback to the derived speed). The result is the largest candidate, `0.0` if none.
 */
object RideSummaryCalculator {
    /** Maximum horizontal accuracy (meters) for a point to be used. */
    const val MAX_ACCURACY_M: Double = 25.0

    /** Minimum derived speed (m/s) for a segment to count as moving. */
    const val MOVING_MIN_SPEED_MPS: Double = 0.5

    /** Speed (m/s, 360 km/h) above which a speed or a segment is considered a GPS glitch. */
    const val MAX_PLAUSIBLE_SPEED_MPS: Double = 100.0

    /** Minimum rise (meters) from the reference altitude to count as elevation gain. */
    const val ELEVATION_THRESHOLD_M: Double = 3.0

    private const val EARTH_RADIUS_M: Double = 6_371_008.8

    fun calculate(points: List<RidePoint>): RideSummary {
        val sorted = points.sortedBy { it.seq }
        val totalS = totalSeconds(sorted)
        val good = sorted.filter { isGood(it) }

        var distanceM = 0.0
        var movingMs = 0L
        var maxSpeedMps = 0.0
        for (i in good.indices) {
            val current = good[i]
            val segment = if (i > 0) segment(good[i - 1], current) else null
            val plausible = segment?.takeIf { it.speedMps <= MAX_PLAUSIBLE_SPEED_MPS }
            if (plausible != null && plausible.speedMps >= MOVING_MIN_SPEED_MPS) {
                distanceM += plausible.distanceM
                movingMs += plausible.dtMs
            }
            val candidate = current.speedMps ?: plausible?.speedMps
            if (candidate != null && candidate <= MAX_PLAUSIBLE_SPEED_MPS && candidate > maxSpeedMps) {
                maxSpeedMps = candidate
            }
        }

        return RideSummary(
            distanceM = Math.round(distanceM),
            totalS = totalS,
            movingS = min(movingMs / 1000L, totalS),
            elevationGainM = Math.round(elevationGain(good)),
            pointCount = points.size,
            maxSpeedMps = maxSpeedMps,
        )
    }

    private fun totalSeconds(sorted: List<RidePoint>): Long {
        if (sorted.size < 2) return 0L
        return ((sorted.last().tMs - sorted.first().tMs) / 1000L).coerceAtLeast(0L)
    }

    private fun isGood(point: RidePoint): Boolean {
        val accuracy = point.accuracyM
        return accuracy == null || accuracy <= MAX_ACCURACY_M
    }

    private class Segment(val distanceM: Double, val dtMs: Long, val speedMps: Double)

    private fun segment(from: RidePoint, to: RidePoint): Segment? {
        val dtMs = to.tMs - from.tMs
        if (dtMs <= 0L) return null
        val dtS = dtMs / 1000.0
        val distanceM = haversineM(from.lat, from.lon, to.lat, to.lon)
        return Segment(distanceM, dtMs, distanceM / dtS)
    }

    private fun elevationGain(good: List<RidePoint>): Double {
        var reference: Double? = null
        var gain = 0.0
        for (point in good) {
            val altitude = point.altitudeM ?: continue
            val ref = reference
            if (ref == null) {
                reference = altitude
            } else if (altitude < ref) {
                reference = altitude
            } else if (altitude - ref >= ELEVATION_THRESHOLD_M) {
                gain += altitude - ref
                reference = altitude
            }
        }
        return gain
    }

    private fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(lon2 - lon1)
        val a = sin(dPhi / 2) * sin(dPhi / 2) + cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
    }
}
