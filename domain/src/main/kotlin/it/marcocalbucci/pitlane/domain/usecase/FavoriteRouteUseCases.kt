package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.FavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteError
import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface CreateFavoriteFromRideResult {
    /**
     * [previousFavoriteRouteId] is the favorite the ride had before and has now lost, or null. That
     * favorite stays live even if it is left without rides.
     */
    data class Created(
        val favorite: FavoriteRoute,
        val previousFavoriteRouteId: String?,
    ) : CreateFavoriteFromRideResult

    data class Invalid(val errors: List<FavoriteRouteError>) : CreateFavoriteFromRideResult

    /** The ride does not exist or is not saved (a ride in `recording` cannot become a favorite). */
    data object RideNotFound : CreateFavoriteFromRideResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : CreateFavoriteFromRideResult
}

/**
 * Creates a favorite route from a saved ride and assigns the ride to it, in one write. A ride
 * belongs to at most one favorite: an existing one is replaced (confirmed decision D4) and reported
 * in `previousFavoriteRouteId`.
 */
class CreateFavoriteFromRide(
    private val rides: RideRepository,
    private val favorites: FavoriteRouteRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String, name: String): CreateFavoriteFromRideResult {
        val ride = rides.find(rideId) as? SavedRide ?: return CreateFavoriteFromRideResult.RideNotFound
        val valid = when (val result = FavoriteRouteValidator.validate(name)) {
            is Validation.Invalid -> return CreateFavoriteFromRideResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val now = time.now()
        val favorite = FavoriteRoute(id = ids.newId(), name = valid, createdAt = now)
        return if (favorites.createFromRide(favorite, rideId, now)) {
            CreateFavoriteFromRideResult.Created(favorite, ride.favoriteRouteId)
        } else {
            CreateFavoriteFromRideResult.Rejected
        }
    }
}

sealed interface RenameFavoriteRouteResult {
    data class Renamed(val favorite: FavoriteRoute) : RenameFavoriteRouteResult

    data class Invalid(val errors: List<FavoriteRouteError>) : RenameFavoriteRouteResult

    data object FavoriteRouteNotFound : RenameFavoriteRouteResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : RenameFavoriteRouteResult
}

/** Renames a favorite route. Duplicate names are allowed; an unchanged name writes nothing. */
class RenameFavoriteRoute(
    private val favorites: FavoriteRouteRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(favoriteRouteId: String, name: String): RenameFavoriteRouteResult {
        val favorite = favorites.find(favoriteRouteId) ?: return RenameFavoriteRouteResult.FavoriteRouteNotFound
        val valid = when (val result = FavoriteRouteValidator.validate(name)) {
            is Validation.Invalid -> return RenameFavoriteRouteResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (valid == favorite.name) return RenameFavoriteRouteResult.Renamed(favorite)
        return if (favorites.rename(favoriteRouteId, valid, time.now())) {
            RenameFavoriteRouteResult.Renamed(favorite.copy(name = valid))
        } else {
            RenameFavoriteRouteResult.Rejected
        }
    }
}

sealed interface DeleteFavoriteRouteResult {
    data object Deleted : DeleteFavoriteRouteResult

    data object FavoriteRouteNotFound : DeleteFavoriteRouteResult

    /**
     * The ride being recorded uses this favorite (confirmed decision D2). Deleting it now would
     * leave the recording ride pointing at a deleted favorite.
     */
    data object InUseByRecording : DeleteFavoriteRouteResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : DeleteFavoriteRouteResult
}

/**
 * Logically deletes a favorite route. Its saved rides stay and lose the assignment. It is blocked
 * while the ride in `recording` uses the favorite.
 */
class DeleteFavoriteRoute(
    private val favorites: FavoriteRouteRepository,
    private val rides: RideRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(favoriteRouteId: String): DeleteFavoriteRouteResult {
        favorites.find(favoriteRouteId) ?: return DeleteFavoriteRouteResult.FavoriteRouteNotFound
        if (rides.findRecording()?.favoriteRouteId == favoriteRouteId) {
            return DeleteFavoriteRouteResult.InUseByRecording
        }
        return if (favorites.softDelete(favoriteRouteId, time.now())) {
            DeleteFavoriteRouteResult.Deleted
        } else {
            DeleteFavoriteRouteResult.Rejected
        }
    }
}
