package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.SavedRide

// Pure state of the ride detail (7m): no Android dependencies.

sealed interface RideDetailUiState {
    data object Loading : RideDetailUiState

    /** The ride does not exist (any more) among the saved rides of the motorcycle. */
    data object NotFound : RideDetailUiState

    /**
     * [folders] and [favorites] are every live folder of the motorcycle and every live favorite, for
     * the choice panels. [favoriteName] is null when the ride has no favorite.
     */
    data class Content(
        val ride: SavedRide,
        val folderName: String,
        val favoriteName: String?,
        val folders: List<RideFolder>,
        val favorites: List<FavoriteRoute>,
    ) : RideDetailUiState
}

object RideDetailLogic {
    fun build(
        rideId: String,
        rides: List<SavedRide>,
        folders: List<RideFolder>,
        favorites: List<FavoriteRoute>,
    ): RideDetailUiState {
        val ride = rides.firstOrNull { it.id == rideId } ?: return RideDetailUiState.NotFound
        return RideDetailUiState.Content(
            ride = ride,
            folderName = folders.firstOrNull { it.id == ride.rideFolderId }?.name.orEmpty(),
            favoriteName = ride.favoriteRouteId?.let { id -> favorites.firstOrNull { it.id == id }?.name },
            folders = folders,
            favorites = favorites,
        )
    }
}
