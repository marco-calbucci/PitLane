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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Detail of one saved ride of the motorcycle it was opened for (7m). It follows the lists, so every
 * change (notes, folder, favorite) shows at once; a ride that disappears becomes
 * [RideDetailUiState.NotFound].
 */
class RideDetailViewModel(
    rideId: String,
    rides: Flow<List<SavedRide>>,
    folders: Flow<List<RideFolder>>,
    favorites: Flow<List<FavoriteRoute>>,
) : ViewModel() {

    val state: StateFlow<RideDetailUiState> =
        combine(rides, folders, favorites) { r, f, v -> RideDetailLogic.build(rideId, r, f, v) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RideDetailUiState.Loading)

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer, motorcycleId: String, rideId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    RideDetailViewModel(
                        rideId = rideId,
                        rides = container.observeSavedRides(motorcycleId),
                        folders = container.observeRideFolders(motorcycleId),
                        favorites = container.observeFavoriteRoutes(),
                    )
                }
            }
    }
}
