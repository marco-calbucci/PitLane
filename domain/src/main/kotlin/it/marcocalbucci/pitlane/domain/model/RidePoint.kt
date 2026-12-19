package it.marcocalbucci.pitlane.domain.model

/**
 * One GPS point of a ride. Time is [tMs] milliseconds since the start of the ride, distances and
 * altitudes are in meters, speed in meters per second (database units). The `require`s mirror the
 * CHECKs of `ride_point` (`seq >= 0`, `t_ms >= 0`, latitude and longitude ranges, non-negative
 * speed and accuracy) and add `isFinite()` on every `Double`, so NaN and infinities never reach the
 * database.
 */
data class RidePoint(
    val seq: Int,
    val tMs: Long,
    val lat: Double,
    val lon: Double,
    val altitudeM: Double?,
    val speedMps: Double?,
    val accuracyM: Double?,
) {
    init {
        require(seq >= 0) { "seq is negative" }
        require(tMs >= 0) { "tMs is negative" }
        require(lat.isFinite() && lat >= -90.0 && lat <= 90.0) { "lat out of range" }
        require(lon.isFinite() && lon >= -180.0 && lon <= 180.0) { "lon out of range" }
        require(altitudeM == null || altitudeM.isFinite()) { "altitudeM is not finite" }
        require(speedMps == null || (speedMps.isFinite() && speedMps >= 0.0)) { "speedMps is negative or not finite" }
        require(accuracyM == null || (accuracyM.isFinite() && accuracyM >= 0.0)) { "accuracyM is negative or not finite" }
    }
}
