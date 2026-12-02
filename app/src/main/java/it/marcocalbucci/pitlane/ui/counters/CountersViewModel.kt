package it.marcocalbucci.pitlane.ui.counters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

sealed interface CountersState {
    data object Loading : CountersState

    /** [history] is in the official order (most recent first). */
    data class Loaded(
        val overview: OdometerOverview,
        val history: List<OdometerReading>,
    ) : CountersState
}

/**
 * Contatori: current values (with the "old data" flags) and the full history of one motorcycle.
 * The instance is built for a given motorcycle: the caller keys it on the moto id and on `usesHours`.
 */
class CountersViewModel(
    motorcycle: Motorcycle,
    observeOdometer: ObserveOdometer,
) : ViewModel() {

    val state: StateFlow<CountersState> = combine(
        observeOdometer(motorcycle),
        observeOdometer.history(motorcycle.id),
    ) { overview, history -> CountersState.Loaded(overview, history) }
        .stateIn<CountersState>(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CountersState.Loading)

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { CountersViewModel(motorcycle, container.observeOdometer) }
            }
    }
}
