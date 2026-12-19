package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.FavoriteRouteRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [FavoriteRouteRepository]. Only live rows are returned. Favorite
 * routes are global: they belong to no motorcycle.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats the checks of the
 * use cases and returns `false`, writing nothing, if they no longer hold. An SQL exception rolls
 * everything back and is rethrown.
 */
class SqlDelightFavoriteRouteRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : FavoriteRouteRepository {
    private val queries = database.favoriteRouteQueries

    override fun observeAll(): Flow<List<FavoriteRoute>> =
        queries.selectActive(::toFavoriteRoute).asFlow().mapToList(ioContext)

    override suspend fun find(id: String): FavoriteRoute? = withContext(ioContext) {
        queries.selectLiveById(id, ::toFavoriteRoute).executeAsOneOrNull()
    }

    /**
     * Inserts the favorite and assigns the ride to it in one transaction. A favorite the ride
     * already had is replaced and stays live, even if left without rides.
     */
    override suspend fun createFromRide(favorite: FavoriteRoute, rideId: String, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                val ride = database.rideQueries.selectLiveById(rideId, ::toRide).executeAsOneOrNull()
                if (ride !is SavedRide) return@transactionWithResult false
                queries.insert(
                    favorite.id,
                    favorite.name,
                    IsoTimestamps.format(favorite.createdAt),
                    timestamp,
                    null,
                )
                database.rideQueries.setFavorite(favorite.id, timestamp, rideId)
                true
            }
        }

    override suspend fun rename(id: String, name: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (queries.selectLiveById(id, ::toFavoriteRoute).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            queries.rename(name, timestamp, id)
            true
        }
    }

    /** The rides of the favorite stay live and lose the assignment, in the same transaction. */
    override suspend fun softDelete(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (queries.selectLiveById(id, ::toFavoriteRoute).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            database.rideQueries.clearFavorite(timestamp, id)
            queries.softDelete(timestamp, id)
            true
        }
    }
}

/** Row mapper for `SELECT * FROM favorite_route`; the generated row type is never named here. */
@Suppress("UNUSED_PARAMETER")
private fun toFavoriteRoute(
    id: String,
    name: String,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): FavoriteRoute = FavoriteRoute(
    id = id,
    name = name,
    createdAt = IsoTimestamps.parse(createdAt),
)
