package it.marcocalbucci.pitlane.ui.counters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Home: the current km/hours of the active motorcycle and whether they are "old".
 * [overview] is null until the first value arrives. The instance is built for a given motorcycle:
 * the caller keys it on the moto id and on `usesHours`.
 */
class HomeViewModel(
    motorcycle: Motorcycle,
    observeOdometer: ObserveOdometer,
) : ViewModel() {

    val overview: StateFlow<OdometerOverview?> = observeOdometer(motorcycle)
        .stateIn<OdometerOverview?>(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer, motorcycle: Motorcycle): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HomeViewModel(motorcycle, container.observeOdometer) }
            }
    }
}
