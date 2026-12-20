package it.marcocalbucci.pitlane.ui.rides

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.DeleteFavoriteRoute
import it.marcocalbucci.pitlane.domain.usecase.DeleteRide
import it.marcocalbucci.pitlane.domain.usecase.DeleteRideFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The delete panel of a ride folder, a favorite or a saved ride: one instance for every opening. */
class RideDeleteViewModel(
    private val request: RideDeleteRequest,
    private val deleteRideFolder: DeleteRideFolder,
    private val deleteFavoriteRoute: DeleteFavoriteRoute,
    private val deleteRide: DeleteRide,
) : ViewModel() {

    private val _state = MutableStateFlow<RideDeleteState>(RideDeleteState.Confirm)
    val state: StateFlow<RideDeleteState> = _state.asStateFlow()

    fun confirm() {
        if (!_state.value.canConfirm) return
        _state.value = RideDeleteState.Deleting
        viewModelScope.launch {
            _state.value = try {
                when (request.kind) {
                    RideDeleteKind.Folder -> folderDeleteStateOf(deleteRideFolder(request.targetId))
                    RideDeleteKind.Favorite -> favoriteDeleteStateOf(deleteFavoriteRoute(request.targetId))
                    RideDeleteKind.Ride -> rideDeleteStateOf(deleteRide(request.targetId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RideDeleteState.Failed(RideDeleteError.Unexpected)
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, request: RideDeleteRequest): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    RideDeleteViewModel(
                        request = request,
                        deleteRideFolder = container.deleteRideFolder,
                        deleteFavoriteRoute = container.deleteFavoriteRoute,
                        deleteRide = container.deleteRide,
                    )
                }
            }
    }
}
