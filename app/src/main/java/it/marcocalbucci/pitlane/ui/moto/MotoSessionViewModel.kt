package it.marcocalbucci.pitlane.ui.moto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.ObserveActiveMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.ObserveMotorcycles
import it.marcocalbucci.pitlane.domain.usecase.SetActiveMotorcycle
import it.marcocalbucci.pitlane.gps.DeleteMotorcycleWithGpsStop
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the app root shows: nothing yet, the Welcome screen, or the app on the active motorcycle. */
sealed interface MotoSessionState {
    data object Loading : MotoSessionState

    /** No motorcycle exists: first start, or the last one was deleted. */
    data object NoMotorcycle : MotoSessionState

    data class Ready(val active: Motorcycle, val motorcycles: List<Motorcycle>) : MotoSessionState
}

/** Motorcycles and the active one, shared by the whole app (one instance, owned by the activity). */
class MotoSessionViewModel(
    observeMotorcycles: ObserveMotorcycles,
    observeActiveMotorcycle: ObserveActiveMotorcycle,
    private val setActiveMotorcycle: SetActiveMotorcycle,
    private val deleteMotorcycle: DeleteMotorcycleWithGpsStop,
) : ViewModel() {

    val state: StateFlow<MotoSessionState> =
        combine(observeMotorcycles(), observeActiveMotorcycle()) { all, active ->
            when {
                all.isEmpty() -> MotoSessionState.NoMotorcycle
                active != null && all.any { it.id == active.id } -> MotoSessionState.Ready(active, all)
                // The two flows are briefly out of step (e.g. just after a deletion or a creation): same
                // fallback as ObserveActiveMotorcycle (the first motorcycle), so the app is never torn down.
                else -> MotoSessionState.Ready(all.first(), all)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MotoSessionState.Loading)

    fun select(id: String) {
        viewModelScope.launch { setActiveMotorcycle(id) }
    }

    fun delete(id: String) {
        viewModelScope.launch { deleteMotorcycle(id) }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MotoSessionViewModel(
                    observeMotorcycles = container.observeMotorcycles,
                    observeActiveMotorcycle = container.observeActiveMotorcycle,
                    setActiveMotorcycle = container.setActiveMotorcycle,
                    deleteMotorcycle = container.deleteMotorcycle,
                )
            }
        }
    }
}
