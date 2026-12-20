package it.marcocalbucci.pitlane.ui.rides

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.CreateFavoriteFromRide
import it.marcocalbucci.pitlane.domain.usecase.CreateRideFolder
import it.marcocalbucci.pitlane.domain.usecase.RenameFavoriteRoute
import it.marcocalbucci.pitlane.domain.usecase.RenameRideFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The name panel of ride folders and favorites (new / rename): one instance for every opening. */
class RideNameViewModel(
    private val request: RideNameRequest,
    private val createRideFolder: CreateRideFolder,
    private val renameRideFolder: RenameRideFolder,
    private val createFavoriteFromRide: CreateFavoriteFromRide,
    private val renameFavoriteRoute: RenameFavoriteRoute,
) : ViewModel() {

    private val _state = MutableStateFlow(RideNameState(name = request.initialName))
    val state: StateFlow<RideNameState> = _state.asStateFlow()

    fun onNameChange(name: String) {
        _state.update { it.withName(name) }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        val invalid = validateRideName(request.kind, current.name)
        if (invalid != null) {
            _state.update { it.copy(error = invalid) }
            return
        }
        _state.value = current.started()
        viewModelScope.launch {
            val failure = try {
                write(current.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RideNameError.Unexpected
            }
            _state.update { it.finished(failure) }
        }
    }

    /** Null when written. */
    private suspend fun write(name: String): RideNameError? = when (request.kind) {
        RideNameKind.NewFolder -> folderSaveError(createRideFolder(request.targetId, name))
        RideNameKind.RenameFolder -> folderSaveError(renameRideFolder(request.targetId, name))
        RideNameKind.NewFavorite -> createFavoriteError(createFavoriteFromRide(request.targetId, name))
        RideNameKind.RenameFavorite -> renameFavoriteError(renameFavoriteRoute(request.targetId, name))
    }

    companion object {
        fun factory(container: AppContainer, request: RideNameRequest): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    RideNameViewModel(
                        request = request,
                        createRideFolder = container.createRideFolder,
                        renameRideFolder = container.renameRideFolder,
                        createFavoriteFromRide = container.createFavoriteFromRide,
                        renameFavoriteRoute = container.renameFavoriteRoute,
                    )
                }
            }
    }
}
