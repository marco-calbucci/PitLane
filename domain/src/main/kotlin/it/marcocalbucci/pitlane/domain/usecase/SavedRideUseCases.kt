package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.FavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.repository.RideFolderRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.rules.RideNotes
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface ChangeSavedRideResult {
    /** The ride as it is now. An unchanged value writes nothing and still answers [Saved]. */
    data class Saved(val ride: SavedRide) : ChangeSavedRideResult

    /** The ride does not exist or is not saved (a ride in `recording` cannot be changed here). */
    data object RideNotFound : ChangeSavedRideResult

    /** The folder is not live or belongs to another motorcycle (confirmed decision D3). */
    data object RideFolderNotFound : ChangeSavedRideResult

    data object FavoriteRouteNotFound : ChangeSavedRideResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : ChangeSavedRideResult
}

/** Stores the notes of a saved ride, normalized with [RideNotes.normalize] (blank becomes null). */
class UpdateRideNotes(
    private val rides: RideRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String, notes: String?): ChangeSavedRideResult {
        val ride = rides.find(rideId) as? SavedRide ?: return ChangeSavedRideResult.RideNotFound
        val normalized = RideNotes.normalize(notes)
        if (normalized == ride.notes) return ChangeSavedRideResult.Saved(ride)
        return if (rides.updateNotes(rideId, normalized, time.now())) {
            ChangeSavedRideResult.Saved(ride.copy(notes = normalized))
        } else {
            ChangeSavedRideResult.Rejected
        }
    }
}

/**
 * Moves a saved ride to another ride folder of the same motorcycle. A folder of another motorcycle
 * answers [ChangeSavedRideResult.RideFolderNotFound] (D3).
 */
class MoveRideToFolder(
    private val rides: RideRepository,
    private val rideFolders: RideFolderRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String, rideFolderId: String): ChangeSavedRideResult {
        val ride = rides.find(rideId) as? SavedRide ?: return ChangeSavedRideResult.RideNotFound
        val folder = rideFolders.find(rideFolderId)
        if (folder == null || folder.motorcycleId != ride.motorcycleId) return ChangeSavedRideResult.RideFolderNotFound
        if (ride.rideFolderId == rideFolderId) return ChangeSavedRideResult.Saved(ride)
        return if (rides.moveToFolder(rideId, rideFolderId, time.now())) {
            ChangeSavedRideResult.Saved(ride.copy(rideFolderId = rideFolderId))
        } else {
            ChangeSavedRideResult.Rejected
        }
    }
}

/**
 * Sets the favorite of a saved ride, replacing the one it had, or clears it (null
 * [favoriteRouteId]). A ride belongs to at most one favorite.
 */
class SetRideFavorite(
    private val rides: RideRepository,
    private val favorites: FavoriteRouteRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String, favoriteRouteId: String?): ChangeSavedRideResult {
        val ride = rides.find(rideId) as? SavedRide ?: return ChangeSavedRideResult.RideNotFound
        if (favoriteRouteId != null && favorites.find(favoriteRouteId) == null) {
            return ChangeSavedRideResult.FavoriteRouteNotFound
        }
        if (ride.favoriteRouteId == favoriteRouteId) return ChangeSavedRideResult.Saved(ride)
        return if (rides.setFavorite(rideId, favoriteRouteId, time.now())) {
            ChangeSavedRideResult.Saved(ride.copy(favoriteRouteId = favoriteRouteId))
        } else {
            ChangeSavedRideResult.Rejected
        }
    }
}

sealed interface DeleteRideResult {
    /**
     * [odometerReadingKept] is true when the ride had created an odometer reading: deleting the ride
     * does not undo it (confirmed decision D5), so the app can say that the reading stays.
     */
    data class Deleted(val odometerReadingKept: Boolean) : DeleteRideResult

    /** The ride does not exist or is not saved (a ride in `recording` is discarded, not deleted). */
    data object RideNotFound : DeleteRideResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : DeleteRideResult
}

/** Logically deletes a saved ride. The odometer reading created by the ride is not touched. */
class DeleteRide(
    private val rides: RideRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(rideId: String): DeleteRideResult {
        val ride = rides.find(rideId) as? SavedRide ?: return DeleteRideResult.RideNotFound
        return if (rides.softDelete(rideId, time.now())) {
            DeleteRideResult.Deleted(odometerReadingKept = ride.odometerReadingId != null)
        } else {
            DeleteRideResult.Rejected
        }
    }
}
