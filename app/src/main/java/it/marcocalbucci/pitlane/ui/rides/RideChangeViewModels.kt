package it.marcocalbucci.pitlane.ui.rides

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.usecase.ChangeSavedRideResult
import it.marcocalbucci.pitlane.domain.usecase.MoveRideToFolder
import it.marcocalbucci.pitlane.domain.usecase.SetRideFavorite
import it.marcocalbucci.pitlane.domain.usecase.UpdateRideNotes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Runs a write of the ride and maps the answer: null when written, an unexpected failure otherwise. */
private suspend fun writeChange(block: suspend () -> ChangeSavedRideResult): RideChangeError? = try {
    changeErrorOf(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    RideChangeError.Unexpected
}

/** The notes panel of the ride detail: one instance for every opening. */
class RideNotesViewModel(
    private val rideId: String,
    initialNotes: String,
    private val updateRideNotes: UpdateRideNotes,
) : ViewModel() {

    private val _state = MutableStateFlow(RideNotesState(initial = initialNotes))
    val state: StateFlow<RideNotesState> = _state.asStateFlow()

    fun onTextChange(text: String) {
        _state.update { it.withText(text) }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        _state.value = current.started()
        viewModelScope.launch {
            val failure = writeChange { updateRideNotes(rideId, current.text) }
            _state.update { it.finished(failure) }
        }
    }

    companion object {
        fun factory(container: AppContainer, rideId: String, initialNotes: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    RideNotesViewModel(
                        rideId = rideId,
                        initialNotes = initialNotes,
                        updateRideNotes = container.updateRideNotes,
                    )
                }
            }
    }
}

/** The folder / favorite choice panel of the ride detail: one instance for every opening. */
class RideChoiceViewModel(
    private val request: RideChoiceRequest,
    private val moveRideToFolder: MoveRideToFolder,
    private val setRideFavorite: SetRideFavorite,
) : ViewModel() {

    private val _state = MutableStateFlow(RideChoiceState())
    val state: StateFlow<RideChoiceState> = _state.asStateFlow()

    /** [id] is the chosen folder or favorite; null (only for a favorite) clears the favorite. */
    fun choose(id: String?) {
        val current = _state.value
        if (!current.canChoose) return
        if (request.kind == RideChoiceKind.Folder && id == null) return
        _state.value = current.started()
        viewModelScope.launch {
            val failure = writeChange {
                when (request.kind) {
                    RideChoiceKind.Folder -> moveRideToFolder(request.rideId, checkNotNull(id))
                    RideChoiceKind.Favorite -> setRideFavorite(request.rideId, id)
                }
            }
            _state.update { it.finished(failure) }
        }
    }

    companion object {
        fun factory(container: AppContainer, request: RideChoiceRequest): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    RideChoiceViewModel(
                        request = request,
                        moveRideToFolder = container.moveRideToFolder,
                        setRideFavorite = container.setRideFavorite,
                    )
                }
            }
    }
}
