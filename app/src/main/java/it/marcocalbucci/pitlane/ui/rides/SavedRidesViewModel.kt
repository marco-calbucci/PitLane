package it.marcocalbucci.pitlane.ui.rides

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.SavedRide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Saved rides, ride folders and favorites of one motorcycle for the Giri tab (7m). One instance per
 * motorcycle (the screen keys it on the motorcycle id). [state] is null while loading.
 *
 * The reference ride of each favorite is looked up again every time a list changes; a change of a
 * ride of ANOTHER motorcycle is seen the next time the tab is opened.
 */
class SavedRidesViewModel(
    private val motorcycleId: String,
    rides: Flow<List<SavedRide>>,
    folders: Flow<List<RideFolder>>,
    favorites: Flow<List<FavoriteRoute>>,
    private val findReferenceRide: suspend (String) -> SavedRide?,
) : ViewModel() {

    private val selection = MutableStateFlow(RidesSelection())

    private class Input(
        val rides: List<SavedRide>,
        val folders: List<RideFolder>,
        val favorites: List<FavoriteRoute>,
        val selection: RidesSelection,
    )

    val state: StateFlow<SavedRidesUiState?> =
        combine(rides, folders, favorites, selection) { r, f, v, s -> Input(r, f, v, s) }
            .map { input ->
                val references = input.favorites.associate { it.id to reference(it.id) }
                SavedRidesLogic.build(
                    motorcycleId = motorcycleId,
                    rides = input.rides,
                    folders = input.folders,
                    favorites = input.favorites,
                    references = references,
                    selection = input.selection,
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun selectSection(section: RidesSection) {
        selection.value = selection.value.withSection(section)
    }

    fun openFolder(folderId: String) {
        selection.value = selection.value.withFolder(folderId)
    }

    fun openFavorite(favoriteId: String) {
        selection.value = selection.value.withFavorite(favoriteId)
    }

    /** Back from an open folder or favorite to the list of its section. */
    fun clearFilter() {
        selection.value = selection.value.cleared()
    }

    /** A failed lookup shows the favorite without a reference ride; the next change tries again. */
    private suspend fun reference(favoriteId: String): SavedRide? = try {
        findReferenceRide(favoriteId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    SavedRidesViewModel(
                        motorcycleId = motorcycleId,
                        rides = container.observeSavedRides(motorcycleId),
                        folders = container.observeRideFolders(motorcycleId),
                        favorites = container.observeFavoriteRoutes(),
                        findReferenceRide = { id -> container.findReferenceRide(id) },
                    )
                }
            }
    }
}
