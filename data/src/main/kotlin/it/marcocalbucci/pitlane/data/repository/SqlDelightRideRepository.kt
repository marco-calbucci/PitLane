package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.Ride
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [RideRepository]. Only live rows are returned; a ride in
 * `recording` is reachable only through [find], [findRecording] and the point reads.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats the checks of the
 * use cases and returns `false`, writing nothing, if they no longer hold. The reads those checks
 * need run inside the same transaction. An SQL exception (foreign key, CHECK, primary key) rolls
 * everything back and is rethrown. [finishRecording] writes the ride, the odometer reading and the
 * link between them in a single transaction.
 */
class SqlDelightRideRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : RideRepository {
    private val queries = database.rideQueries
    private val pointQueries = database.ridePointQueries

    override fun observeSaved(motorcycleId: String): Flow<List<SavedRide>> =
        queries.selectSavedByMotorcycle(motorcycleId, ::toRide).asFlow().mapToList(ioContext)
            .map { it.filterIsInstance<SavedRide>() }

    override fun observeSavedByFolder(rideFolderId: String): Flow<List<SavedRide>> =
        queries.selectSavedByFolder(rideFolderId, ::toRide).asFlow().mapToList(ioContext)
            .map { it.filterIsInstance<SavedRide>() }

    override fun observeSavedByFavorite(favoriteRouteId: String): Flow<List<SavedRide>> =
        queries.selectSavedByFavorite(favoriteRouteId, ::toRide).asFlow().mapToList(ioContext)
            .map { it.filterIsInstance<SavedRide>() }

    override suspend fun find(id: String): Ride? = withContext(ioContext) {
        queries.selectLiveById(id, ::toRide).executeAsOneOrNull()
    }

    override suspend fun findRecording(): RecordingRide? = withContext(ioContext) {
        queries.selectRecording(::toRide).executeAsOneOrNull() as? RecordingRide
    }

    override suspend fun findReferenceRide(favoriteRouteId: String): SavedRide? = withContext(ioContext) {
        queries.selectReferenceRide(favoriteRouteId, ::toRide).executeAsOneOrNull() as? SavedRide
    }

    override suspend fun listPoints(rideId: String): List<RidePoint> = withContext(ioContext) {
        pointQueries.selectByRide(rideId, ::toRidePoint).executeAsList()
    }

    override suspend fun countPoints(rideId: String): Int = withContext(ioContext) {
        pointQueries.countByRide(rideId).executeAsOne().toInt()
    }

    override suspend fun lastPoint(rideId: String): RidePoint? = withContext(ioContext) {
        pointQueries.selectLastByRide(rideId, ::toRidePoint).executeAsOneOrNull()
    }

    override suspend fun startRecording(ride: RecordingRide, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (queries.selectRecording().executeAsList().isNotEmpty()) return@transactionWithResult false
            if (database.motorcycleQueries.selectLiveById(ride.motorcycleId).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            if (liveRideFolderMotorcycleId(ride.rideFolderId) != ride.motorcycleId) {
                return@transactionWithResult false
            }
            val favoriteId = ride.favoriteRouteId
            if (favoriteId != null &&
                database.favoriteRouteQueries.selectLiveById(favoriteId).executeAsOneOrNull() == null
            ) {
                return@transactionWithResult false
            }
            queries.insert(
                ride.id,
                ride.motorcycleId,
                ride.rideFolderId,
                favoriteId,
                STATUS_RECORDING,
                IsoTimestamps.format(ride.startedAt),
                null,
                IsoTimestamps.formatDate(ride.rideDate),
                null,
                null,
                null,
                null,
                null,
                null,
                if (ride.updateOdometer) 1L else 0L,
                null,
                null,
                IsoTimestamps.format(ride.createdAt),
                timestamp,
                null,
            )
            true
        }
    }

    override suspend fun appendPoints(rideId: String, points: List<RidePoint>): Boolean = withContext(ioContext) {
        database.transactionWithResult {
            if (queries.selectLiveById(rideId, ::toRide).executeAsOneOrNull() !is RecordingRide) {
                return@transactionWithResult false
            }
            points.forEach {
                pointQueries.insert(rideId, it.seq.toLong(), it.tMs, it.lat, it.lon, it.altitudeM, it.speedMps, it.accuracyM)
            }
            true
        }
    }

    override suspend fun discardRecording(rideId: String): Boolean = withContext(ioContext) {
        database.transactionWithResult {
            if (queries.selectLiveById(rideId, ::toRide).executeAsOneOrNull() !is RecordingRide) {
                return@transactionWithResult false
            }
            pointQueries.deleteByRide(rideId)
            queries.deleteRecording(rideId)
            true
        }
    }

    override suspend fun finishRecording(
        rideId: String,
        endedAt: Instant,
        summary: RideSummary,
        outcome: RideOdometerOutcome,
        now: Instant,
    ): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val ride = queries.selectLiveById(rideId, ::toRide).executeAsOneOrNull() as? RecordingRide
                ?: return@transactionWithResult false
            if (endedAt < ride.startedAt) return@transactionWithResult false
            if (pointQueries.countByRide(rideId).executeAsOne() == 0L) return@transactionWithResult false
            if (outcome is RideOdometerOutcome.Reading &&
                (outcome.reading.motorcycleId != ride.motorcycleId || !ride.updateOdometer)
            ) {
                return@transactionWithResult false
            }
            // The reading goes first: the ride row references it.
            if (outcome is RideOdometerOutcome.Reading) {
                val reading = outcome.reading
                database.odometerReadingQueries.insert(
                    reading.id,
                    reading.motorcycleId,
                    IsoTimestamps.formatDate(reading.readingDate),
                    reading.kmM,
                    reading.hoursS,
                    reading.notes,
                    reading.source.toDbValue(),
                    timestamp,
                    timestamp,
                    null,
                )
            }
            queries.markSaved(
                IsoTimestamps.format(endedAt),
                summary.distanceM,
                summary.totalS,
                summary.movingS,
                summary.elevationGainM,
                summary.pointCount.toLong(),
                summary.maxSpeedMps,
                timestamp,
                rideId,
            )
            if (outcome is RideOdometerOutcome.Reading) {
                queries.setOdometerReading(outcome.reading.id, timestamp, rideId)
            }
            true
        }
    }

    override suspend fun updateNotes(id: String, notes: String?, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (queries.selectLiveById(id, ::toRide).executeAsOneOrNull() !is SavedRide) {
                return@transactionWithResult false
            }
            queries.updateNotes(notes, timestamp, id)
            true
        }
    }

    override suspend fun moveToFolder(id: String, rideFolderId: String, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                val ride = queries.selectLiveById(id, ::toRide).executeAsOneOrNull() as? SavedRide
                    ?: return@transactionWithResult false
                if (liveRideFolderMotorcycleId(rideFolderId) != ride.motorcycleId) {
                    return@transactionWithResult false
                }
                queries.moveToFolder(rideFolderId, timestamp, id)
                true
            }
        }

    override suspend fun setFavorite(id: String, favoriteRouteId: String?, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                if (queries.selectLiveById(id, ::toRide).executeAsOneOrNull() !is SavedRide) {
                    return@transactionWithResult false
                }
                if (favoriteRouteId != null &&
                    database.favoriteRouteQueries.selectLiveById(favoriteRouteId).executeAsOneOrNull() == null
                ) {
                    return@transactionWithResult false
                }
                queries.setFavorite(favoriteRouteId, timestamp, id)
                true
            }
        }

    /** Points stay until the purge; the odometer reading created by the ride is not touched. */
    override suspend fun softDelete(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (queries.selectLiveById(id, ::toRide).executeAsOneOrNull() !is SavedRide) {
                return@transactionWithResult false
            }
            queries.softDelete(timestamp, id)
            true
        }
    }

    /** Motorcycle of a live ride folder, or null if the folder does not exist or is deleted. */
    private fun liveRideFolderMotorcycleId(rideFolderId: String): String? =
        database.rideFolderQueries
            .selectLiveById(rideFolderId) { _, motorcycleId, _, _, _, _, _ -> motorcycleId }
            .executeAsOneOrNull()

    private companion object {
        const val STATUS_RECORDING = "recording"
    }
}

/**
 * Row mapper for `SELECT * FROM ride`; the generated row type is never named here. Internal:
 * [SqlDelightFavoriteRouteRepository] uses it to check that a ride is saved.
 */
@Suppress("LongParameterList", "UNUSED_PARAMETER", "CyclomaticComplexMethod")
internal fun toRide(
    id: String,
    motorcycleId: String,
    rideFolderId: String,
    favoriteRouteId: String?,
    status: String,
    startedAt: String,
    endedAt: String?,
    rideDate: String,
    distanceM: Long?,
    totalS: Long?,
    movingS: Long?,
    elevationGainM: Long?,
    pointCount: Long?,
    maxSpeedMps: Double?,
    updateOdometer: Long,
    odometerReadingId: String?,
    notes: String?,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): Ride = when (status) {
    "recording" -> RecordingRide(
        id = id,
        motorcycleId = motorcycleId,
        rideFolderId = rideFolderId,
        favoriteRouteId = favoriteRouteId,
        startedAt = IsoTimestamps.parse(startedAt),
        rideDate = IsoTimestamps.parseDate(rideDate),
        updateOdometer = updateOdometer != 0L,
        createdAt = IsoTimestamps.parse(createdAt),
    )

    "saved" -> SavedRide(
        id = id,
        motorcycleId = motorcycleId,
        rideFolderId = rideFolderId,
        favoriteRouteId = favoriteRouteId,
        startedAt = IsoTimestamps.parse(startedAt),
        rideDate = IsoTimestamps.parseDate(rideDate),
        updateOdometer = updateOdometer != 0L,
        createdAt = IsoTimestamps.parse(createdAt),
        endedAt = IsoTimestamps.parse(checkNotNull(endedAt) { "saved ride without ended_at" }),
        summary = RideSummary(
            distanceM = checkNotNull(distanceM) { "saved ride without distance_m" },
            totalS = checkNotNull(totalS) { "saved ride without total_s" },
            movingS = checkNotNull(movingS) { "saved ride without moving_s" },
            elevationGainM = checkNotNull(elevationGainM) { "saved ride without elevation_gain_m" },
            pointCount = checkNotNull(pointCount) { "saved ride without point_count" }.toInt(),
            maxSpeedMps = checkNotNull(maxSpeedMps) { "saved ride without max_speed_mps" },
        ),
        odometerReadingId = odometerReadingId,
        notes = notes,
    )

    else -> error("Unknown ride.status: $status")
}

/** Row mapper for `SELECT * FROM ride_point`; the generated row type is never named here. */
@Suppress("UNUSED_PARAMETER")
private fun toRidePoint(
    rideId: String,
    seq: Long,
    tMs: Long,
    lat: Double,
    lon: Double,
    altitudeM: Double?,
    speedMps: Double?,
    accuracyM: Double?,
): RidePoint = RidePoint(
    seq = seq.toInt(),
    tMs = tMs,
    lat = lat,
    lon = lon,
    altitudeM = altitudeM,
    speedMps = speedMps,
    accuracyM = accuracyM,
)
