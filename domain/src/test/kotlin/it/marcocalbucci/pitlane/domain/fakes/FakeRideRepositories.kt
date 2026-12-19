package it.marcocalbucci.pitlane.domain.fakes

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.Ride
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.FavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.repository.RideFolderRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun testRideFolder(
    id: String,
    motorcycleId: String = "moto-1",
    name: String = "Cartella $id",
    isSystem: Boolean = false,
): RideFolder = RideFolder(
    id = id,
    motorcycleId = motorcycleId,
    name = name,
    isSystem = isSystem,
    createdAt = TEST_NOW,
)

fun testFavorite(id: String, name: String = "Preferito $id"): FavoriteRoute =
    FavoriteRoute(id = id, name = name, createdAt = TEST_NOW)

fun testRecordingRide(
    id: String = "ride-1",
    motorcycleId: String = "moto-1",
    rideFolderId: String = "rf-1",
    favoriteRouteId: String? = null,
    startedAt: Instant = TEST_NOW,
    rideDate: LocalDate = TEST_TODAY,
    updateOdometer: Boolean = false,
): RecordingRide = RecordingRide(
    id = id,
    motorcycleId = motorcycleId,
    rideFolderId = rideFolderId,
    favoriteRouteId = favoriteRouteId,
    startedAt = startedAt,
    rideDate = rideDate,
    updateOdometer = updateOdometer,
    createdAt = startedAt,
)

fun testSavedRide(
    id: String = "ride-1",
    motorcycleId: String = "moto-1",
    rideFolderId: String = "rf-1",
    favoriteRouteId: String? = null,
    startedAt: Instant = TEST_NOW,
    rideDate: LocalDate = TEST_TODAY,
    updateOdometer: Boolean = false,
    endedAt: Instant = startedAt.plusSeconds(60),
): SavedRide = SavedRide(
    id = id,
    motorcycleId = motorcycleId,
    rideFolderId = rideFolderId,
    favoriteRouteId = favoriteRouteId,
    startedAt = startedAt,
    rideDate = rideDate,
    updateOdometer = updateOdometer,
    createdAt = startedAt,
    endedAt = endedAt,
    summary = RideSummary(
        distanceM = 1_000,
        totalS = 60,
        movingS = 50,
        elevationGainM = 0,
        pointCount = 2,
        maxSpeedMps = 10.0,
    ),
    odometerReadingId = null,
    notes = null,
)

/** A point every 3 seconds moving north by about 33 meters, so the derived speed is about 11 m/s. */
fun testRidePoint(
    seq: Int,
    tMs: Long = seq * 3_000L,
    lat: Double = 44.0 + seq * 0.0003,
    lon: Double = 12.0,
    altitudeM: Double? = null,
    speedMps: Double? = null,
    accuracyM: Double? = 5.0,
): RidePoint = RidePoint(
    seq = seq,
    tMs = tMs,
    lat = lat,
    lon = lon,
    altitudeM = altitudeM,
    speedMps = speedMps,
    accuracyM = accuracyM,
)

/** [count] consecutive points starting at [firstSeq]. */
fun testRidePoints(count: Int, firstSeq: Int = 0): List<RidePoint> =
    (firstSeq until firstSeq + count).map { testRidePoint(it) }

/**
 * In-memory rides and points. Only the checks the use cases rely on are repeated here; the
 * conditional writes return false, writing nothing, when [rejectWrites] is set or the ride is not in
 * the right state. [writes] has one entry per applied write, like "start:ride-1"; [outcomes] keeps the
 * odometer outcome of every finished ride. A logically deleted ride is simply removed.
 * When [odometer] is given, finishing a ride with a reading inserts it there, with `created_at` = now
 * like the real repository. [afterListPoints] runs right after [listPoints] has read the points: a test
 * uses it to simulate points arriving between the reading and the write.
 */
class FakeRideRepository(
    initial: List<Ride> = emptyList(),
    initialPoints: Map<String, List<RidePoint>> = emptyMap(),
    private val odometer: FakeOdometerRepository? = null,
) : RideRepository {
    private val rides = MutableStateFlow(initial)
    private val pointsByRide: MutableMap<String, MutableList<RidePoint>> =
        initialPoints.mapValues { it.value.toMutableList() }.toMutableMap()

    private val newestFirst: Comparator<SavedRide> =
        compareByDescending<SavedRide> { it.startedAt }.thenByDescending { it.id }

    val all: List<Ride> get() = rides.value

    val writes = mutableListOf<String>()

    val outcomes = mutableListOf<RideOdometerOutcome>()

    var rejectWrites = false

    var afterListPoints: (suspend (String) -> Unit)? = null

    fun pointsOf(rideId: String): List<RidePoint> = pointsByRide[rideId].orEmpty()

    /** Used by the fake favorite routes when a favorite is deleted. */
    fun clearFavorite(favoriteRouteId: String) {
        rides.value = rides.value.map {
            if (it is SavedRide && it.favoriteRouteId == favoriteRouteId) it.copy(favoriteRouteId = null) else it
        }
    }

    private fun saved(): List<SavedRide> = rides.value.filterIsInstance<SavedRide>()

    override fun observeSaved(motorcycleId: String): Flow<List<SavedRide>> =
        rides.map { saved().filter { it.motorcycleId == motorcycleId }.sortedWith(newestFirst) }

    override fun observeSavedByFolder(rideFolderId: String): Flow<List<SavedRide>> =
        rides.map { saved().filter { it.rideFolderId == rideFolderId }.sortedWith(newestFirst) }

    override fun observeSavedByFavorite(favoriteRouteId: String): Flow<List<SavedRide>> =
        rides.map { saved().filter { it.favoriteRouteId == favoriteRouteId }.sortedWith(newestFirst) }

    override suspend fun find(id: String): Ride? = rides.value.firstOrNull { it.id == id }

    override suspend fun findRecording(): RecordingRide? = rides.value.filterIsInstance<RecordingRide>().firstOrNull()

    override suspend fun findReferenceRide(favoriteRouteId: String): SavedRide? =
        saved()
            .filter { it.favoriteRouteId == favoriteRouteId }
            .sortedWith(compareBy<SavedRide> { it.startedAt }.thenBy { it.id })
            .firstOrNull()

    override suspend fun listPoints(rideId: String): List<RidePoint> {
        val result = pointsOf(rideId).sortedBy { it.seq }
        afterListPoints?.invoke(rideId)
        return result
    }

    override suspend fun countPoints(rideId: String): Int = pointsOf(rideId).size

    override suspend fun lastPoint(rideId: String): RidePoint? = pointsOf(rideId).maxByOrNull { it.seq }

    override suspend fun startRecording(ride: RecordingRide, now: Instant): Boolean {
        if (rejectWrites || findRecording() != null) return false
        writes.add("start:${ride.id}")
        rides.value = rides.value + ride
        return true
    }

    override suspend fun appendPoints(rideId: String, points: List<RidePoint>): Boolean {
        if (rejectWrites || find(rideId) !is RecordingRide) return false
        writes.add("append:$rideId:${points.size}")
        pointsByRide.getOrPut(rideId) { mutableListOf() }.addAll(points)
        return true
    }

    override suspend fun discardRecording(rideId: String): Boolean {
        if (rejectWrites || find(rideId) !is RecordingRide) return false
        writes.add("discard:$rideId")
        pointsByRide.remove(rideId)
        rides.value = rides.value.filterNot { it.id == rideId }
        return true
    }

    override suspend fun finishRecording(
        rideId: String,
        endedAt: Instant,
        summary: RideSummary,
        outcome: RideOdometerOutcome,
        now: Instant,
    ): Boolean {
        val ride = find(rideId) as? RecordingRide ?: return false
        if (rejectWrites || pointsOf(rideId).isEmpty() || endedAt < ride.startedAt) return false
        if (outcome is RideOdometerOutcome.Reading &&
            (outcome.reading.motorcycleId != ride.motorcycleId || !ride.updateOdometer)
        ) {
            return false
        }
        writes.add("finish:$rideId")
        outcomes.add(outcome)
        if (outcome is RideOdometerOutcome.Reading) odometer?.insert(outcome.reading.copy(createdAt = now))
        val finished = SavedRide(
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
            odometerReadingId = (outcome as? RideOdometerOutcome.Reading)?.reading?.id,
            notes = null,
        )
        rides.value = rides.value.map { if (it.id == rideId) finished else it }
        return true
    }

    override suspend fun updateNotes(id: String, notes: String?, now: Instant): Boolean =
        changeSaved(id, "notes") { it.copy(notes = notes) }

    override suspend fun moveToFolder(id: String, rideFolderId: String, now: Instant): Boolean =
        changeSaved(id, "move") { it.copy(rideFolderId = rideFolderId) }

    override suspend fun setFavorite(id: String, favoriteRouteId: String?, now: Instant): Boolean =
        changeSaved(id, "favorite") { it.copy(favoriteRouteId = favoriteRouteId) }

    override suspend fun softDelete(id: String, now: Instant): Boolean {
        if (rejectWrites || saved().none { it.id == id }) return false
        writes.add("delete:$id")
        rides.value = rides.value.filterNot { it.id == id }
        return true
    }

    private fun changeSaved(id: String, label: String, transform: (SavedRide) -> SavedRide): Boolean {
        if (rejectWrites || saved().none { it.id == id }) return false
        writes.add("$label:$id")
        rides.value = rides.value.map { if (it is SavedRide && it.id == id) transform(it) else it }
        return true
    }
}

/**
 * In-memory ride folders. [hasRides] tells whether a folder holds rides (saved or recording);
 * [rejectWrites] makes every conditional write return false. [writes] has one entry per applied
 * write, like "create:rf2".
 */
class FakeRideFolderRepository(
    initial: List<RideFolder> = emptyList(),
    private val hasRides: (String) -> Boolean = { false },
) : RideFolderRepository {
    private val folders = MutableStateFlow(initial)

    val all: List<RideFolder> get() = folders.value

    val writes = mutableListOf<String>()

    var rejectWrites = false

    override fun observeAll(motorcycleId: String): Flow<List<RideFolder>> =
        folders.map { list -> list.filter { it.motorcycleId == motorcycleId } }

    override suspend fun listAll(motorcycleId: String): List<RideFolder> =
        folders.value.filter { it.motorcycleId == motorcycleId }

    override suspend fun find(id: String): RideFolder? = folders.value.firstOrNull { it.id == id }

    override suspend fun create(folder: RideFolder, now: Instant): Boolean {
        if (rejectWrites || folder.isSystem) return false
        writes.add("create:${folder.id}")
        folders.value = folders.value + folder
        return true
    }

    override suspend fun rename(id: String, name: String, now: Instant): Boolean {
        if (rejectWrites || find(id) == null) return false
        writes.add("rename:$id")
        folders.value = folders.value.map { if (it.id == id) it.copy(name = name) else it }
        return true
    }

    override suspend fun softDeleteIfEmpty(id: String, now: Instant): Boolean {
        val folder = find(id)
        if (rejectWrites || folder == null || folder.isSystem || hasRides(id)) return false
        writes.add("delete:$id")
        folders.value = folders.value.filterNot { it.id == id }
        return true
    }
}

/**
 * In-memory favorite routes. When [rides] is given, [createFromRide] requires a saved ride and
 * assigns the favorite to it, and [softDelete] removes the assignment from its rides.
 */
class FakeFavoriteRouteRepository(
    initial: List<FavoriteRoute> = emptyList(),
    private val rides: FakeRideRepository? = null,
) : FavoriteRouteRepository {
    private val favorites = MutableStateFlow(initial)

    val all: List<FavoriteRoute> get() = favorites.value

    val writes = mutableListOf<String>()

    var rejectWrites = false

    override fun observeAll(): Flow<List<FavoriteRoute>> = favorites

    override suspend fun find(id: String): FavoriteRoute? = favorites.value.firstOrNull { it.id == id }

    override suspend fun createFromRide(favorite: FavoriteRoute, rideId: String, now: Instant): Boolean {
        if (rejectWrites || (rides != null && rides.find(rideId) !is SavedRide)) return false
        writes.add("create:${favorite.id}")
        favorites.value = favorites.value + favorite
        rides?.setFavorite(rideId, favorite.id, now)
        return true
    }

    override suspend fun rename(id: String, name: String, now: Instant): Boolean {
        if (rejectWrites || find(id) == null) return false
        writes.add("rename:$id")
        favorites.value = favorites.value.map { if (it.id == id) it.copy(name = name) else it }
        return true
    }

    override suspend fun softDelete(id: String, now: Instant): Boolean {
        if (rejectWrites || find(id) == null) return false
        writes.add("delete:$id")
        favorites.value = favorites.value.filterNot { it.id == id }
        rides?.clearFavorite(id)
        return true
    }
}
