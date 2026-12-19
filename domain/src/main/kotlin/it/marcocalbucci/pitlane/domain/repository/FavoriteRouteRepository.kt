package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the favorite routes. They are global (valid for every motorcycle) and only
 * live rows are returned. A ride belongs to at most one favorite.
 *
 * Contract for the implementation: as in [FolderRepository], every write that returns a Boolean
 * must repeat the checks inside its transaction and return false, writing nothing, if they no
 * longer hold.
 */
interface FavoriteRouteRepository {
    /** Every live favorite route, in any order. */
    fun observeAll(): Flow<List<FavoriteRoute>>

    /** Returns null if the favorite does not exist or is logically deleted. */
    suspend fun find(id: String): FavoriteRoute?

    /**
     * In one transaction: inserts [favorite] and assigns the ride [rideId] to it, replacing any
     * favorite the ride already had. False if the ride is gone or not saved.
     */
    suspend fun createFromRide(favorite: FavoriteRoute, rideId: String, now: Instant): Boolean

    /** False if the favorite no longer exists. */
    suspend fun rename(id: String, name: String, now: Instant): Boolean

    /**
     * Logical deletion, in one transaction: the rides of the favorite stay and lose the
     * assignment. False if the favorite no longer exists.
     */
    suspend fun softDelete(id: String, now: Instant): Boolean
}
