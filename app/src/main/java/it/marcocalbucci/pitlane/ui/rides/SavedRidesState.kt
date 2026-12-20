package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.SavedRide
import java.util.Locale

// Pure logic of the saved rides, folders and favorites shown in the Giri tab (7m): no Android dependencies.

/** The three lists of the Giri tab. */
enum class RidesSection { Rides, Folders, Favorites }

/**
 * What the Giri tab shows: a section and, inside Cartelle or Preferiti, optionally one open folder
 * or favorite (its rides are listed). Folders are flat, so there is no deeper level.
 */
data class RidesSelection(
    val section: RidesSection = RidesSection.Rides,
    val folderId: String? = null,
    val favoriteId: String? = null,
) {
    /** Changing section always closes an open folder or favorite. */
    fun withSection(newSection: RidesSection): RidesSelection = RidesSelection(section = newSection)

    fun withFolder(id: String): RidesSelection = RidesSelection(section = RidesSection.Folders, folderId = id)

    fun withFavorite(id: String): RidesSelection = RidesSelection(section = RidesSection.Favorites, favoriteId = id)

    /** Back to the list of the section. */
    fun cleared(): RidesSelection = RidesSelection(section = section)

    /** Forgets an open folder or favorite that no longer exists (deleted meanwhile). */
    fun reconciled(folderIds: Set<String>, favoriteIds: Set<String>): RidesSelection =
        copy(
            folderId = folderId?.takeIf { it in folderIds },
            favoriteId = favoriteId?.takeIf { it in favoriteIds },
        )
}

/** A ride folder with the number of saved rides of the active motorcycle inside it. */
data class FolderRow(val folder: RideFolder, val rideCount: Int)

/**
 * A favorite route with the number of saved rides of the ACTIVE motorcycle that belong to it.
 * [reference] is the derived reference ride (it can belong to another motorcycle: favorites are
 * global) or null if the favorite has no live saved ride.
 */
data class FavoriteRow(val favorite: FavoriteRoute, val rideCount: Int, val reference: SavedRide?)

data class SavedRidesUiState(
    val motorcycleId: String,
    val selection: RidesSelection,
    /** Saved rides of the active motorcycle, newest first. */
    val rides: List<SavedRide>,
    val folders: List<FolderRow>,
    val favorites: List<FavoriteRow>,
) {
    val folderNames: Map<String, String> = folders.associate { it.folder.id to it.folder.name }
    val favoriteNames: Map<String, String> = favorites.associate { it.favorite.id to it.favorite.name }

    val openFolder: RideFolder? =
        selection.folderId?.let { id -> folders.firstOrNull { it.folder.id == id }?.folder }

    val openFavorite: FavoriteRow? =
        selection.favoriteId?.let { id -> favorites.firstOrNull { it.favorite.id == id } }

    /** The rides to list for the current selection (empty when a section shows folders or favorites). */
    val visibleRides: List<SavedRide> = when (selection.section) {
        RidesSection.Rides -> rides
        RidesSection.Folders ->
            selection.folderId?.let { id -> rides.filter { it.rideFolderId == id } }.orEmpty()
        RidesSection.Favorites ->
            selection.favoriteId?.let { id -> rides.filter { it.favoriteRouteId == id } }.orEmpty()
    }
}

object SavedRidesLogic {
    /** Newest first, ties broken by id (same order as the repository). */
    val RideOrder: Comparator<SavedRide> =
        compareByDescending<SavedRide> { it.startedAt }.thenByDescending { it.id }

    /** System folder first, then by name; each with its number of rides. */
    fun folderRows(folders: List<RideFolder>, rides: List<SavedRide>): List<FolderRow> =
        folders.sortedWith(RideFolder.Order).map { folder ->
            FolderRow(folder, rides.count { it.rideFolderId == folder.id })
        }

    /** By name ignoring case, then id. [references] maps a favorite id to its reference ride. */
    fun favoriteRows(
        favorites: List<FavoriteRoute>,
        rides: List<SavedRide>,
        references: Map<String, SavedRide?>,
    ): List<FavoriteRow> =
        favorites.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id })).map { favorite ->
            FavoriteRow(
                favorite = favorite,
                rideCount = rides.count { it.favoriteRouteId == favorite.id },
                reference = references[favorite.id],
            )
        }

    fun build(
        motorcycleId: String,
        rides: List<SavedRide>,
        folders: List<RideFolder>,
        favorites: List<FavoriteRoute>,
        references: Map<String, SavedRide?>,
        selection: RidesSelection,
    ): SavedRidesUiState {
        val ordered = rides.sortedWith(RideOrder)
        return SavedRidesUiState(
            motorcycleId = motorcycleId,
            selection = selection.reconciled(
                folderIds = folders.map { it.id }.toSet(),
                favoriteIds = favorites.map { it.id }.toSet(),
            ),
            rides = ordered,
            folders = folderRows(folders, ordered),
            favorites = favoriteRows(favorites, ordered, references),
        )
    }
}
